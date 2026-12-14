package com.hmp.sales.feature.user.service;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.user.service.impl.RoleServiceImpl;
import com.hmp.sales.feature.user.dto.PermissionResponse;
import com.hmp.sales.feature.user.dto.RolePermissionsResponse;
import com.hmp.sales.feature.user.dto.RoleResponse;
import com.hmp.sales.feature.user.dto.UpdateRolePermissionsRequest;
import com.hmp.sales.feature.user.entity.Permission;
import com.hmp.sales.feature.user.entity.Role;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.RolePermission;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.PermissionRepository;
import com.hmp.sales.feature.user.repository.RolePermissionRepository;
import com.hmp.sales.feature.user.repository.RoleRepository;
import com.hmp.sales.feature.user.repository.UserRepository;
import com.hmp.sales.security.PermissionAuthorizationManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AdminRoleService Unit Tests")
class AdminRoleServiceTest {

        @Mock
        private RoleRepository roleRepository;

        @Mock
        private PermissionRepository permissionRepository;

        @Mock
        private RolePermissionRepository rolePermissionRepository;

        @Mock
        private UserRepository userRepository;

        @Mock
        private StringRedisTemplate stringRedisTemplate;

        @Mock
        private ApplicationEventPublisher eventPublisher;

        @Mock
        private PermissionAuthorizationManager permissionAuthorizationManager;

        private RoleServiceImpl adminRoleService;

        private Role customerRole;
        private Permission priceViewPerm;
        private Permission orderCreatePerm;

        @BeforeEach
        void setUp() {
                adminRoleService = new RoleServiceImpl(
                                roleRepository,
                                permissionRepository,
                                rolePermissionRepository,
                                userRepository,
                                stringRedisTemplate,
                                permissionAuthorizationManager,
                                eventPublisher);
                customerRole = Role.builder()
                                .id(3)
                                .roleCode(RoleCode.CUSTOMER)
                                .roleName("Khách hàng")
                                .isDeleted(false)
                                .build();

                priceViewPerm = Permission.builder()
                                .id(1)
                                .permissionName("PRODUCT_PRICE_VIEW")
                                .module("PRODUCT")
                                .isDeleted(false)
                                .build();

                orderCreatePerm = Permission.builder()
                                .id(2)
                                .permissionName("ORDER_CREATE")
                                .module("ORDER")
                                .isDeleted(false)
                                .build();
        }

        @Test
        @DisplayName("listRoles: Trả về danh sách vai trò sắp xếp theo ID")
        void listRoles_Success() {
                Role adminRole = Role.builder()
                                .id(1)
                                .roleCode(RoleCode.ADMIN)
                                .roleName("Quản trị viên")
                                .description("Toàn quyền")
                                .isDeleted(false)
                                .build();
                when(roleRepository.findAllByIsDeletedFalse()).thenReturn(List.of(customerRole, adminRole));

                List<RoleResponse> roles = adminRoleService.listRoles();

                assertThat(roles).hasSize(2);
                assertThat(roles.get(0).id()).isEqualTo(1);
                assertThat(roles.get(0).roleCode()).isEqualTo(RoleCode.ADMIN);
                assertThat(roles.get(1).id()).isEqualTo(3);
        }

        @Test
        @DisplayName("listPermissions: Trả về danh mục quyền hạn sắp xếp theo ID")
        void listPermissions_Success() {
                when(permissionRepository.findAllByIsDeletedFalse())
                                .thenReturn(List.of(orderCreatePerm, priceViewPerm));

                List<PermissionResponse> permissions = adminRoleService.listPermissions();

                assertThat(permissions).hasSize(2);
                assertThat(permissions.get(0).id()).isEqualTo(1);
                assertThat(permissions.get(0).permissionName()).isEqualTo("PRODUCT_PRICE_VIEW");
                assertThat(permissions.get(1).id()).isEqualTo(2);
        }

        @Test
        @DisplayName("getRolePermissions: Trả về danh sách quyền của vai trò thành công")
        void getRolePermissions_Success() {
                when(roleRepository.findById(3)).thenReturn(Optional.of(customerRole));
                when(rolePermissionRepository.findPermissionsByRoleId(3)).thenReturn(List.of(orderCreatePerm));

                RolePermissionsResponse response = adminRoleService.getRolePermissions(3);

                assertThat(response.roleId()).isEqualTo(3);
                assertThat(response.roleName()).isEqualTo("Khách hàng");
                assertThat(response.permissions()).containsExactly("ORDER_CREATE");
        }

        @Test
        @DisplayName("getRolePermissions: Ném ResourceNotFoundException khi vai trò không tồn tại")
        void getRolePermissions_NotFound_ThrowsException() {
                when(roleRepository.findById(999)).thenReturn(Optional.empty());

                assertThatThrownBy(() -> adminRoleService.getRolePermissions(999))
                                .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("updateRolePermissions: Cập nhật quyền thành công và ghi log audit + trigger forced token revocation")
        void updateRolePermissions_Success() {
                List<String> newPermNames = List.of("PRODUCT_PRICE_VIEW", "ORDER_CREATE");
                UpdateRolePermissionsRequest request = new UpdateRolePermissionsRequest(newPermNames);

                when(roleRepository.findById(3)).thenReturn(Optional.of(customerRole));
                when(permissionRepository.findByPermissionNameInAndIsDeletedFalse(newPermNames))
                                .thenReturn(List.of(priceViewPerm, orderCreatePerm));

                // Giả sử trước đó đã có ORDER_CREATE
                when(rolePermissionRepository.findPermissionsByRoleId(3)).thenReturn(List.of(orderCreatePerm));
                RolePermission existingOrderCreate = new RolePermission(customerRole, orderCreatePerm);
                existingOrderCreate.setIsDeleted(false);
                when(rolePermissionRepository.findByIdRoleId(3))
                                .thenReturn(new ArrayList<>(List.of(existingOrderCreate)));

                User customer1 = User.builder().id(101L).build();
                when(userRepository.findByRoleCode(RoleCode.CUSTOMER)).thenReturn(List.of(customer1));

                RolePermissionsResponse response = adminRoleService.updateRolePermissions(3, request, 999L);

                assertThat(response.roleId()).isEqualTo(3);
                assertThat(response.permissions()).containsExactlyInAnyOrder("PRODUCT_PRICE_VIEW", "ORDER_CREATE");

                verify(rolePermissionRepository).saveAll(anyList());
                verify(permissionAuthorizationManager).loadCache();
                ArgumentCaptor<SystemAuditEvent> captor = ArgumentCaptor.forClass(SystemAuditEvent.class);
                verify(eventPublisher).publishEvent(captor.capture());
                SystemAuditEvent event = captor.getValue();
                assertThat(event.actorId()).isEqualTo(999L);
                assertThat(event.action()).isEqualTo("ROLE_PERMISSIONS_UPDATED");
                assertThat(event.entityType()).isEqualTo("ROLE");
                assertThat(event.entityId()).isEqualTo(3L);
                assertThat(event.oldValue()).isEqualTo("{\"permissions\":[\"ORDER_CREATE\"]}");
                assertThat(event.newValue()).isEqualTo("{\"permissions\":[\"ORDER_CREATE\",\"PRODUCT_PRICE_VIEW\"]}");
        }

        @Test
        @DisplayName("updateRolePermissions: Ném BusinessRuleException khi danh sách có quyền không hợp lệ")
        void updateRolePermissions_InvalidPermissionName_ThrowsException() {
                List<String> requestedNames = List.of("INVALID_PERMISSION_NAME");
                UpdateRolePermissionsRequest request = new UpdateRolePermissionsRequest(requestedNames);

                when(roleRepository.findById(3)).thenReturn(Optional.of(customerRole));
                when(permissionRepository.findByPermissionNameInAndIsDeletedFalse(requestedNames))
                                .thenReturn(List.of()); // Không tìm thấy trong DB

                assertThatThrownBy(() -> adminRoleService.updateRolePermissions(3, request, 999L))
                                .isInstanceOf(BusinessRuleException.class)
                                .hasMessageContaining("chứa các quyền không hợp lệ");
        }

        @Test
        @DisplayName("updateRolePermissions: Chặn gỡ bỏ quyền cốt lõi của ADMIN")
        void updateRolePermissions_AdminMissingCriticalPermission_ThrowsException() {
                Role adminRole = Role.builder()
                                .id(1)
                                .roleCode(RoleCode.ADMIN)
                                .roleName("Quản trị viên")
                                .isDeleted(false)
                                .build();
                UpdateRolePermissionsRequest request = new UpdateRolePermissionsRequest(
                                List.of("ROLE_PERMISSION_VIEW", "ROLE_PERMISSION_UPDATE", "ROLE_VIEW_ALL"));

                when(roleRepository.findById(1)).thenReturn(Optional.of(adminRole));

                assertThatThrownBy(() -> adminRoleService.updateRolePermissions(1, request, 999L))
                                .isInstanceOf(BusinessRuleException.class)
                                .hasMessageContaining("PERMISSION_VIEW_ALL");
        }

        @Test
        @DisplayName("updateRolePermissions: Cho phép cập nhật quyền ADMIN khi giữ đủ quyền cốt lõi")
        void updateRolePermissions_AdminWithCriticalPermissions_Success() {
                Role adminRole = Role.builder()
                                .id(1)
                                .roleCode(RoleCode.ADMIN)
                                .roleName("Quản trị viên")
                                .isDeleted(false)
                                .build();
                Permission roleViewAll = Permission.builder()
                                .id(8)
                                .permissionName("ROLE_VIEW_ALL")
                                .module("ROLE")
                                .isDeleted(false)
                                .build();
                Permission permViewAll = Permission.builder()
                                .id(9)
                                .permissionName("PERMISSION_VIEW_ALL")
                                .module("ROLE")
                                .isDeleted(false)
                                .build();
                Permission rolePermView = Permission.builder()
                                .id(10)
                                .permissionName("ROLE_PERMISSION_VIEW")
                                .module("ROLE")
                                .isDeleted(false)
                                .build();
                Permission rolePermUpdate = Permission.builder()
                                .id(11)
                                .permissionName("ROLE_PERMISSION_UPDATE")
                                .module("ROLE")
                                .isDeleted(false)
                                .build();
                List<String> newPermNames = List.of(
                                "ROLE_VIEW_ALL",
                                "PERMISSION_VIEW_ALL",
                                "ROLE_PERMISSION_VIEW",
                                "ROLE_PERMISSION_UPDATE");
                UpdateRolePermissionsRequest request = new UpdateRolePermissionsRequest(newPermNames);

                when(roleRepository.findById(1)).thenReturn(Optional.of(adminRole));
                when(permissionRepository.findByPermissionNameInAndIsDeletedFalse(newPermNames))
                                .thenReturn(List.of(roleViewAll, permViewAll, rolePermView, rolePermUpdate));
                when(rolePermissionRepository.findPermissionsByRoleId(1))
                                .thenReturn(List.of(roleViewAll, permViewAll, rolePermView, rolePermUpdate));
                RolePermission rp0 = new RolePermission(adminRole, roleViewAll);
                rp0.setIsDeleted(false);
                RolePermission rp1 = new RolePermission(adminRole, permViewAll);
                rp1.setIsDeleted(false);
                RolePermission rp2 = new RolePermission(adminRole, rolePermView);
                rp2.setIsDeleted(false);
                RolePermission rp3 = new RolePermission(adminRole, rolePermUpdate);
                rp3.setIsDeleted(false);
                when(rolePermissionRepository.findByIdRoleId(1)).thenReturn(List.of(rp0, rp1, rp2, rp3));
                when(userRepository.findByRoleCode(RoleCode.ADMIN)).thenReturn(List.of());

                RolePermissionsResponse response = adminRoleService.updateRolePermissions(1, request, 999L);

                assertThat(response.roleId()).isEqualTo(1);
                assertThat(response.permissions())
                                .containsExactlyInAnyOrder(
                                                "ROLE_VIEW_ALL",
                                                "PERMISSION_VIEW_ALL",
                                                "ROLE_PERMISSION_VIEW",
                                                "ROLE_PERMISSION_UPDATE");
                verify(permissionAuthorizationManager).loadCache();
        }
}
