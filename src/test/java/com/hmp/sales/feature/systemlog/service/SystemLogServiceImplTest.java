package com.hmp.sales.feature.systemlog.service;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.util.RequestAuditContext;
import com.hmp.sales.feature.systemlog.dto.SystemLogDetailResponse;
import com.hmp.sales.feature.systemlog.dto.SystemLogSearchRequest;
import com.hmp.sales.feature.systemlog.dto.SystemLogSummaryResponse;
import com.hmp.sales.feature.systemlog.entity.SystemLog;
import com.hmp.sales.feature.systemlog.event.SecurityAuditEvent;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.systemlog.repository.SystemLogRepository;
import com.hmp.sales.feature.systemlog.service.impl.SystemLogServiceImpl;
import com.hmp.sales.feature.user.entity.Role;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("SystemLogServiceImpl Unit Tests")
class SystemLogServiceImplTest {

    @Mock
    private SystemLogRepository systemLogRepository;

    @Mock
    private UserRepository userRepository;

    private SystemLogServiceImpl systemLogService;

    @BeforeEach
    void setUp() {
        systemLogService = new SystemLogServiceImpl(systemLogRepository, userRepository);
    }

    @Test
    @DisplayName("recordAudit - Lưu đầy đủ metadata HTTP, entityCode và status SUCCESS")
    void recordAudit_success() {
        User user = User.builder().id(10L).fullName("Admin").build();
        when(userRepository.getReferenceById(10L)).thenReturn(user);
        RequestAuditContext ctx = new RequestAuditContext(
                "192.168.1.50", "Mozilla/5.0", "Chrome 131 trên Windows 10", "POST", "/api/v1/manager/products");
        SystemAuditEvent event = new SystemAuditEvent(
                10L, "PRODUCT_CREATED", "PRODUCT", 100L, "Tạo sản phẩm mới", null, null, ctx);

        systemLogService.recordAudit(event);

        ArgumentCaptor<SystemLog> captor = ArgumentCaptor.forClass(SystemLog.class);
        verify(systemLogRepository).save(captor.capture());
        SystemLog saved = captor.getValue();
        assertThat(saved.getAction()).isEqualTo("PRODUCT_CREATED");
        assertThat(saved.getEntityType()).isEqualTo("PRODUCT");
        assertThat(saved.getEntityId()).isEqualTo(100L);
        assertThat(saved.getEntityCode()).isEqualTo("#SP100");
        assertThat(saved.getIpAddress()).isEqualTo("192.168.1.50");
        assertThat(saved.getDeviceInfo()).isEqualTo("Chrome 131 trên Windows 10");
        assertThat(saved.getUserAgent()).isEqualTo("Mozilla/5.0");
        assertThat(saved.getHttpMethod()).isEqualTo("POST");
        assertThat(saved.getEndpoint()).isEqualTo("/api/v1/manager/products");
        assertThat(saved.getStatus()).isEqualTo("SUCCESS");
        assertThat(saved.getUser()).isEqualTo(user);
    }

    @Test
    @DisplayName("logWithChange - Lưu bản ghi kèm trước/sau state")
    void logWithChange_success() {
        systemLogService.logWithChange(null, "SYSTEM_SETTING_UPDATED", "SYSTEM_SETTING", 1L,
                "Đổi cấu hình", "{\"value\":30}", "{\"value\":60}");

        ArgumentCaptor<SystemLog> captor = ArgumentCaptor.forClass(SystemLog.class);
        verify(systemLogRepository).save(captor.capture());
        SystemLog saved = captor.getValue();
        assertThat(saved.getUser()).isNull();
        assertThat(saved.getEntityCode()).isEqualTo("#CFG1");
        assertThat(saved.getOldValue()).isEqualTo("{\"value\":30}");
        assertThat(saved.getNewValue()).isEqualTo("{\"value\":60}");
    }

    @Test
    @DisplayName("recordSecurity - Lưu bản ghi bảo mật với status FAILED và errorMessage")
    void recordSecurity_savesFailedStatus() {
        RequestAuditContext ctx = new RequestAuditContext(
                "10.10.0.1", "PostmanRuntime/7.43.0", "Postman API Client", "POST", "/api/v1/auth/google");
        SecurityAuditEvent event = new SecurityAuditEvent(
                1L, "LOGIN_BLOCKED_LOCKED_ACCOUNT", "USER", 1L, "Chặn đăng nhập tài khoản khóa", ctx);

        systemLogService.recordSecurity(event);

        ArgumentCaptor<SystemLog> captor = ArgumentCaptor.forClass(SystemLog.class);
        verify(systemLogRepository).save(captor.capture());
        SystemLog saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo("FAILED");
        assertThat(saved.getErrorMessage()).isEqualTo("Chặn đăng nhập tài khoản khóa");
        assertThat(saved.getIpAddress()).isEqualTo("10.10.0.1");
        assertThat(saved.getDeviceInfo()).isEqualTo("Postman API Client");
    }

    @Test
    @DisplayName("search - Truy xuất actorName, actorEmail, actorRole từ User và lọc bỏ hậu tố UUID xóa mềm")
    void search_mapsActorFromUser() {
        Role role = Role.builder().roleCode(RoleCode.ADMIN).build();
        User actor = User.builder()
                .id(1L)
                .fullName("Nguyễn Văn A")
                .email("admin@hmp.vn_550e8400-e29b-41d4-a716-446655440000")
                .role(role)
                .build();
        SystemLog entry = SystemLog.builder()
                .id(9001L)
                .user(actor)
                .action("PRODUCT_UPDATED")
                .entityType("PRODUCT")
                .entityId(100L)
                .entityCode("#SP100")
                .description("Cập nhật sản phẩm")
                .deviceInfo("Chrome 131 trên Windows 10")
                .ipAddress("127.0.0.1")
                .status("SUCCESS")
                .createdAt(Instant.now())
                .build();
        Page<SystemLog> page = new PageImpl<>(List.of(entry));
        when(systemLogRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(page);

        SystemLogSearchRequest req = new SystemLogSearchRequest(null, "PRODUCT_UPDATED", null, null, null, null, null);
        Page<SystemLogSummaryResponse> res = systemLogService.search(req, 0, 10);

        assertThat(res.getContent()).hasSize(1);
        SystemLogSummaryResponse item = res.getContent().get(0);
        assertThat(item.logId()).isEqualTo(9001L);
        assertThat(item.userId()).isEqualTo(1L);
        assertThat(item.actorName()).isEqualTo("Nguyễn Văn A");
        assertThat(item.actorEmail()).isEqualTo("admin@hmp.vn");
        assertThat(item.actorRole()).isEqualTo("ROLE_ADMIN");
        assertThat(item.entityCode()).isEqualTo("#SP100");
        assertThat(item.deviceInfo()).isEqualTo("Chrome 131 trên Windows 10");
        assertThat(item.status()).isEqualTo("SUCCESS");
    }

    @Test
    @DisplayName("search - Ném BusinessRuleException khi khoảng ngày không hợp lệ")
    void search_invalidDateRange_throwsBusinessRuleException() {
        SystemLogSearchRequest req = new SystemLogSearchRequest(
                null, null, LocalDate.of(2026, 10, 5), LocalDate.of(2026, 10, 1), null, null, null);
        assertThatThrownBy(() -> systemLogService.search(req, 0, 10))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("getById - Trả về chi tiết đầy đủ bao gồm thông tin user, thiết bị và endpoint")
    void getById_found_returnsDetail() {
        Role role = Role.builder().roleCode(RoleCode.MANAGER).build();
        User actor = User.builder().id(20L).fullName("Trần Văn B").email("manager@hmp.vn").role(role).build();
        SystemLog entry = SystemLog.builder()
                .id(9001L)
                .user(actor)
                .action("PRODUCT_UPDATED")
                .entityType("PRODUCT")
                .entityId(100L)
                .entityCode("#SP100")
                .description("Cập nhật")
                .oldValue("{\"name\":\"A\"}")
                .newValue("{\"name\":\"B\"}")
                .ipAddress("127.0.0.1")
                .deviceInfo("Chrome 131 trên Windows 10")
                .userAgent("Mozilla/5.0")
                .httpMethod("PATCH")
                .endpoint("/api/v1/manager/products/100")
                .status("SUCCESS")
                .createdAt(Instant.now())
                .build();
        when(systemLogRepository.findByIdAndIsDeletedFalse(9001L)).thenReturn(Optional.of(entry));

        SystemLogDetailResponse res = systemLogService.getById(9001L);
        assertThat(res.logId()).isEqualTo(9001L);
        assertThat(res.actorName()).isEqualTo("Trần Văn B");
        assertThat(res.actorEmail()).isEqualTo("manager@hmp.vn");
        assertThat(res.actorRole()).isEqualTo("ROLE_MANAGER");
        assertThat(res.entityCode()).isEqualTo("#SP100");
        assertThat(res.deviceInfo()).isEqualTo("Chrome 131 trên Windows 10");
        assertThat(res.httpMethod()).isEqualTo("PATCH");
        assertThat(res.endpoint()).isEqualTo("/api/v1/manager/products/100");
        assertThat(res.ipAddress()).isEqualTo("127.0.0.1");
    }

    @Test
    @DisplayName("getById - Ném ResourceNotFoundException khi không tìm thấy")
    void getById_notFound_throwsException() {
        when(systemLogRepository.findByIdAndIsDeletedFalse(9999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> systemLogService.getById(9999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
