package com.hmp.sales.feature.user.service;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.UnauthorizedOperationException;
import com.hmp.sales.feature.order.repository.OrderRepository;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.user.dto.UserSearchRequest;
import com.hmp.sales.feature.user.dto.UserStatusResponse;
import com.hmp.sales.feature.user.dto.UserSummaryResponse;
import com.hmp.sales.feature.user.entity.AuthProvider;
import com.hmp.sales.feature.user.entity.Role;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.entity.UserStatus;
import com.hmp.sales.feature.user.repository.CustomerAddressRepository;
import com.hmp.sales.feature.user.repository.RoleRepository;
import com.hmp.sales.feature.user.repository.UserRepository;
import com.hmp.sales.feature.user.service.impl.UserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ManagerUserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private CustomerAddressRepository customerAddressRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private UserServiceImpl userService;

    private User customerUser;
    private User adminUser;

    @BeforeEach
    void setUp() {
        userService = new UserServiceImpl(
                userRepository, roleRepository, stringRedisTemplate,
                customerAddressRepository, orderRepository, eventPublisher);

        Role customerRole = Role.builder().id(3).roleCode(RoleCode.CUSTOMER).roleName("Khách hàng").build();
        Role adminRole = Role.builder().id(1).roleCode(RoleCode.ADMIN).roleName("Quản trị viên").build();

        customerUser = User.builder()
                .id(10L)
                .fullName("Nguyễn Văn A")
                .email("khach@hmp.vn")
                .authProvider(AuthProvider.GOOGLE)
                .status(UserStatus.ACTIVE)
                .role(customerRole)
                .isDeleted(false)
                .build();

        adminUser = User.builder()
                .id(1L)
                .fullName("Admin HMP")
                .email("admin@hmp.vn")
                .authProvider(AuthProvider.GOOGLE)
                .status(UserStatus.ACTIVE)
                .role(adminRole)
                .isDeleted(false)
                .build();
    }

    @Test
    @DisplayName("Manager tìm kiếm với filter role=ADMIN trả về trang rỗng")
    void searchUsersForManager_roleAdmin_returnsEmptyPage() {
        UserSearchRequest request = new UserSearchRequest(null, RoleCode.ADMIN, null, 0, 20);
        Page<UserSummaryResponse> result = userService.searchUsersForManager(request);
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Manager tìm kiếm trả về danh sách hợp lệ")
    @SuppressWarnings("unchecked")
    void searchUsersForManager_validRequest_returnsPage() {
        when(userRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(customerUser)));

        UserSearchRequest request = new UserSearchRequest("Nguyễn", null, null, 0, 20);
        Page<UserSummaryResponse> result = userService.searchUsersForManager(request);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).email()).isEqualTo("khach@hmp.vn");
    }

    @Test
    @DisplayName("Manager khóa tài khoản khách hàng thành công và ghi SystemAuditEvent")
    void lockUserForManager_customer_successAndPublishesAudit() {
        when(userRepository.findById(10L)).thenReturn(Optional.of(customerUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserStatusResponse response = userService.lockUserForManager(10L, 2L);

        assertThat(response.status()).isEqualTo(UserStatus.LOCKED);
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, org.mockito.Mockito.atLeastOnce()).publishEvent(eventCaptor.capture());
        boolean hasAuditEvent = eventCaptor.getAllValues().stream()
                .anyMatch(e -> e instanceof SystemAuditEvent audit
                        && "USER_LOCKED".equals(audit.action())
                        && Long.valueOf(2L).equals(audit.actorId())
                        && audit.description().contains("Quản lý"));
        assertThat(hasAuditEvent).isTrue();
    }

    @Test
    @DisplayName("Manager mở khóa tài khoản khách hàng thành công và ghi SystemAuditEvent")
    void unlockUserForManager_customer_successAndPublishesAudit() {
        customerUser.setStatus(UserStatus.LOCKED);
        when(userRepository.findById(10L)).thenReturn(Optional.of(customerUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserStatusResponse response = userService.unlockUserForManager(10L, 2L);

        assertThat(response.status()).isEqualTo(UserStatus.ACTIVE);
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, org.mockito.Mockito.atLeastOnce()).publishEvent(eventCaptor.capture());
        boolean hasAuditEvent = eventCaptor.getAllValues().stream()
                .anyMatch(e -> e instanceof SystemAuditEvent audit
                        && "USER_UNLOCKED".equals(audit.action())
                        && Long.valueOf(2L).equals(audit.actorId())
                        && audit.description().contains("Quản lý"));
        assertThat(hasAuditEvent).isTrue();
    }

    @Test
    @DisplayName("Manager không thể xem hoặc khóa tài khoản ADMIN")
    void managerOperations_onAdminUser_throwsUnauthorized() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));

        assertThatThrownBy(() -> userService.getUserDetailForManager(1L))
                .isInstanceOf(UnauthorizedOperationException.class);
        assertThatThrownBy(() -> userService.lockUserForManager(1L, 2L))
                .isInstanceOf(UnauthorizedOperationException.class);
    }

    @Test
    @DisplayName("Manager không thể tự khóa chính mình")
    void lockUserForManager_self_throwsBusinessRule() {
        customerUser.getRole().setRoleCode(RoleCode.MANAGER);
        when(userRepository.findById(10L)).thenReturn(Optional.of(customerUser));

        assertThatThrownBy(() -> userService.lockUserForManager(10L, 10L))
                .isInstanceOf(BusinessRuleException.class);
    }
}
