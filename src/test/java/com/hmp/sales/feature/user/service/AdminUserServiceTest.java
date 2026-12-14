package com.hmp.sales.feature.user.service;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.response.PageResponse;
import com.hmp.sales.feature.order.dto.ManagerOrderSummaryResponse;
import com.hmp.sales.feature.order.entity.Order;
import com.hmp.sales.feature.order.entity.OrderStatus;
import com.hmp.sales.feature.order.repository.OrderRepository;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.user.service.impl.UserServiceImpl;
import com.hmp.sales.feature.user.dto.AddressResponse;
import com.hmp.sales.feature.user.dto.CreateManagerRequest;
import com.hmp.sales.feature.user.dto.UserProfileResponse;
import com.hmp.sales.feature.user.dto.UserStatusResponse;
import com.hmp.sales.feature.user.dto.UserSummaryResponse;
import com.hmp.sales.feature.user.entity.AddressStatus;
import com.hmp.sales.feature.user.entity.CustomerAddress;
import com.hmp.sales.feature.user.entity.Role;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.entity.UserStatus;
import com.hmp.sales.feature.user.repository.CustomerAddressRepository;
import com.hmp.sales.feature.user.repository.RoleRepository;
import com.hmp.sales.feature.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AdminUserService Unit Tests")
class AdminUserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private CustomerAddressRepository customerAddressRepository;

    @Mock
    private OrderRepository orderRepository;

    private UserServiceImpl adminUserService;

    private User activeUser;
    private User lockedUser;
    private Role customerRole;
    private Role managerRole;

    @BeforeEach
    void setUp() {
        adminUserService = new UserServiceImpl(
                userRepository,
                roleRepository,
                stringRedisTemplate,
                customerAddressRepository,
                orderRepository,
                eventPublisher);
        customerRole = Role.builder()
                .id(3)
                .roleCode(RoleCode.CUSTOMER)
                .roleName("Khách hàng")
                .isDeleted(false)
                .build();

        managerRole = Role.builder()
                .id(2)
                .roleCode(RoleCode.MANAGER)
                .roleName("Quản lý")
                .isDeleted(false)
                .build();

        activeUser = User.builder()
                .id(10L)
                .fullName("Nguyễn Văn A")
                .email("vana@example.com")
                .status(UserStatus.ACTIVE)
                .role(customerRole)
                .isDeleted(false)
                .build();

        lockedUser = User.builder()
                .id(20L)
                .fullName("Trần Thị B")
                .email("thib@example.com")
                .status(UserStatus.LOCKED)
                .role(customerRole)
                .isDeleted(false)
                .build();
    }

    @Nested
    @DisplayName("Nghiệp vụ khóa tài khoản (lockUser)")
    class LockUserTests {

        @Test
        @DisplayName("Khóa tài khoản thành công khi user đang ACTIVE")
        void lockUser_Success() {
            when(userRepository.findById(10L)).thenReturn(Optional.of(activeUser));
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

            UserStatusResponse response = adminUserService.lockUser(10L, 999L);

            assertThat(response.userId()).isEqualTo(10L);
            assertThat(response.status()).isEqualTo(UserStatus.LOCKED);
            assertThat(activeUser.getStatus()).isEqualTo(UserStatus.LOCKED);
            ArgumentCaptor<SystemAuditEvent> captor = ArgumentCaptor.forClass(SystemAuditEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue().actorId()).isEqualTo(999L);
            assertThat(captor.getValue().action()).isEqualTo("USER_LOCKED");
            assertThat(captor.getValue().entityType()).isEqualTo("USER");
            assertThat(captor.getValue().entityId()).isEqualTo(10L);
        }

        @Test
        @DisplayName("Ném lỗi khi Admin cố tình tự khóa tài khoản của chính mình")
        void lockUser_SelfLock_ThrowsException() {
            when(userRepository.findById(10L)).thenReturn(Optional.of(activeUser));

            assertThatThrownBy(() -> adminUserService.lockUser(10L, 10L))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Admin không thể tự khóa tài khoản của chính mình");
        }

        @Test
        @DisplayName("Ném lỗi khi khóa user đã ở trạng thái LOCKED")
        void lockUser_AlreadyLocked_ThrowsException() {
            when(userRepository.findById(20L)).thenReturn(Optional.of(lockedUser));

            assertThatThrownBy(() -> adminUserService.lockUser(20L, 999L))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("trạng thái khóa");
        }

        @Test
        @DisplayName("Ném lỗi khi không tìm thấy tài khoản người dùng")
        void lockUser_NotFound_ThrowsException() {
            when(userRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> adminUserService.lockUser(99L, 999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Nghiệp vụ mở khóa tài khoản (unlockUser)")
    class UnlockUserTests {

        @Test
        @DisplayName("Mở khóa thành công khi user đang LOCKED")
        void unlockUser_Success() {
            when(userRepository.findById(20L)).thenReturn(Optional.of(lockedUser));
            when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

            UserStatusResponse response = adminUserService.unlockUser(20L, 999L);

            assertThat(response.userId()).isEqualTo(20L);
            assertThat(response.status()).isEqualTo(UserStatus.ACTIVE);
            assertThat(lockedUser.getStatus()).isEqualTo(UserStatus.ACTIVE);
            ArgumentCaptor<SystemAuditEvent> captor = ArgumentCaptor.forClass(SystemAuditEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue().actorId()).isEqualTo(999L);
            assertThat(captor.getValue().action()).isEqualTo("USER_UNLOCKED");
            assertThat(captor.getValue().entityType()).isEqualTo("USER");
            assertThat(captor.getValue().entityId()).isEqualTo(20L);
        }

        @Test
        @DisplayName("Ném lỗi khi mở khóa user đang ACTIVE")
        void unlockUser_AlreadyActive_ThrowsException() {
            when(userRepository.findById(10L)).thenReturn(Optional.of(activeUser));

            assertThatThrownBy(() -> adminUserService.unlockUser(10L, 999L))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("hoạt động");
        }
    }

    @Nested
    @DisplayName("Nghiệp vụ xóa mềm người dùng (softDeleteUser)")
    class SoftDeleteUserTests {

        @Test
        @DisplayName("Xóa mềm thành công: gắn hậu tố UUID vào email, đánh dấu isDeleted = true và status = LOCKED")
        void softDeleteUser_Success() {
            when(userRepository.findById(10L)).thenReturn(Optional.of(activeUser));

            adminUserService.softDeleteUser(10L, 999L);

            assertThat(activeUser.getIsDeleted()).isTrue();
            assertThat(activeUser.getStatus()).isEqualTo(UserStatus.LOCKED);
            assertThat(activeUser.getEmail()).startsWith("vana@example.com_");
            verify(userRepository, times(2)).save(activeUser);
            ArgumentCaptor<SystemAuditEvent> captor = ArgumentCaptor.forClass(SystemAuditEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue().actorId()).isEqualTo(999L);
            assertThat(captor.getValue().action()).isEqualTo("USER_SOFT_DELETED");
            assertThat(captor.getValue().entityType()).isEqualTo("USER");
            assertThat(captor.getValue().entityId()).isEqualTo(10L);
        }

        @Test
        @DisplayName("Xóa mềm thành công người dùng có cả phone và providerSubject: gắn hậu tố UUID vào tất cả các trường")
        void softDeleteUser_WithPhoneAndProviderSubject_AppendsSuffixToAll() {
            activeUser.setPhone("0987654321");
            activeUser.setProviderSubject("google-sub-12345");
            when(userRepository.findById(10L)).thenReturn(Optional.of(activeUser));

            adminUserService.softDeleteUser(10L, 999L);

            assertThat(activeUser.getIsDeleted()).isTrue();
            assertThat(activeUser.getStatus()).isEqualTo(UserStatus.LOCKED);
            assertThat(activeUser.getEmail()).startsWith("vana@example.com_");
            assertThat(activeUser.getPhone()).startsWith("0987654321_");
            assertThat(activeUser.getProviderSubject()).startsWith("google-sub-12345_");
            verify(userRepository, times(2)).save(activeUser);
        }

        @Test
        @DisplayName("Ném lỗi khi Admin tự xóa tài khoản của chính mình")
        void softDeleteUser_SelfDelete_ThrowsException() {
            when(userRepository.findById(10L)).thenReturn(Optional.of(activeUser));

            assertThatThrownBy(() -> adminUserService.softDeleteUser(10L, 10L))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Admin không thể tự xóa tài khoản của chính mình");
        }
    }

    @Nested
    @DisplayName("Nghiệp vụ tạo tài khoản Manager (createManager)")
    class CreateManagerTests {

        @Test
        @DisplayName("Tạo Manager thành công khi email chưa tồn tại")
        void createManager_Success() {
            CreateManagerRequest request = new CreateManagerRequest("manager@company.com", "Quản lý kho");

            when(userRepository.existsByEmailAndIsDeletedFalse("manager@company.com")).thenReturn(false);
            when(roleRepository.findByRoleCodeAndIsDeletedFalse(RoleCode.MANAGER)).thenReturn(Optional.of(managerRole));
            when(userRepository.save(any(User.class))).thenAnswer(inv -> {
                User u = inv.getArgument(0);
                u.setId(100L);
                return u;
            });

            UserSummaryResponse response = adminUserService.createManager(request, 999L);

            assertThat(response.userId()).isEqualTo(100L);
            assertThat(response.email()).isEqualTo("manager@company.com");
            assertThat(response.fullName()).isEqualTo("Quản lý kho");
            assertThat(response.status()).isEqualTo(UserStatus.ACTIVE);
            assertThat(response.role()).isEqualTo("MANAGER");
            ArgumentCaptor<SystemAuditEvent> captor = ArgumentCaptor.forClass(SystemAuditEvent.class);
            verify(eventPublisher).publishEvent(captor.capture());
            assertThat(captor.getValue().actorId()).isEqualTo(999L);
            assertThat(captor.getValue().action()).isEqualTo("MANAGER_CREATED");
            assertThat(captor.getValue().entityType()).isEqualTo("USER");
            assertThat(captor.getValue().entityId()).isEqualTo(100L);
        }

        @Test
        @DisplayName("Ném lỗi khi email đã được sử dụng")
        void createManager_DuplicateEmail_ThrowsException() {
            CreateManagerRequest request = new CreateManagerRequest("existing@company.com", "Quản lý");
            when(userRepository.existsByEmailAndIsDeletedFalse("existing@company.com")).thenReturn(true);

            assertThatThrownBy(() -> adminUserService.createManager(request, 999L))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("đã được sử dụng");
        }
    }

    @Nested
    @DisplayName("Nghiệp vụ xem chi tiết, địa chỉ và đơn hàng của người dùng")
    class UserDetailTests {

        @Test
        @DisplayName("Lấy thông tin chi tiết người dùng thành công")
        void getUserDetail_Success() {
            when(userRepository.findById(10L)).thenReturn(Optional.of(activeUser));

            UserProfileResponse response = adminUserService.getUserDetail(10L);

            assertThat(response.userId()).isEqualTo(10L);
            assertThat(response.fullName()).isEqualTo("Nguyễn Văn A");
            assertThat(response.email()).isEqualTo("vana@example.com");
            assertThat(response.role()).isEqualTo("CUSTOMER");
        }

        @Test
        @DisplayName("Ném ResourceNotFoundException khi không tìm thấy người dùng")
        void getUserDetail_NotFound_ThrowsException() {
            when(userRepository.findById(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> adminUserService.getUserDetail(999L))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("Lấy danh sách địa chỉ đặt hàng có phân trang")
        void getUserAddresses_Success() {
            when(userRepository.findById(10L)).thenReturn(Optional.of(activeUser));
            CustomerAddress addr = CustomerAddress.builder()
                    .id(1L)
                    .customer(activeUser)
                    .addressLine("123 Lê Lợi")
                    .province("TP.HCM")
                    .district("Quận 1")
                    .ward("Bến Nghé")
                    .isDefault(true)
                    .status(AddressStatus.ACTIVE)
                    .isDeleted(false)
                    .build();
            PageRequest pageable = PageRequest.of(0, 5);
            when(customerAddressRepository.findByCustomerIdAndIsDeletedFalseOrderByIsDefaultDescCreatedAtDesc(10L, pageable))
                    .thenReturn(new PageImpl<>(List.of(addr), pageable, 1));

            PageResponse<AddressResponse> result = adminUserService.getUserAddresses(10L, pageable);

            assertThat(result.result()).hasSize(1);
            assertThat(result.result().get(0).address()).isEqualTo("123 Lê Lợi");
            assertThat(result.meta().totalElements()).isEqualTo(1);
        }

        @Test
        @DisplayName("Lấy lịch sử đơn hàng của người dùng có phân trang")
        void getUserOrders_Success() {
            when(userRepository.findById(10L)).thenReturn(Optional.of(activeUser));
            Order order = Order.builder()
                    .id(55L)
                    .customer(activeUser)
                    .receiverName("Nguyễn Văn A")
                    .receiverPhone("0987654321")
                    .status(OrderStatus.PENDING)
                    .totalAmount(500000L)
                    .isDeleted(false)
                    .build();
            PageRequest pageable = PageRequest.of(0, 4);
            when(orderRepository.findByCustomerIdAndIsDeletedFalseOrderByCreatedAtDesc(10L, pageable))
                    .thenReturn(new PageImpl<>(List.of(order), pageable, 1));

            PageResponse<ManagerOrderSummaryResponse> result = adminUserService.getUserOrders(10L, pageable);

            assertThat(result.result()).hasSize(1);
            assertThat(result.result().get(0).orderId()).isEqualTo(55L);
            assertThat(result.meta().totalElements()).isEqualTo(1);
        }
    }
}
