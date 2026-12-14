package com.hmp.sales.feature.systemlog.listener;

import com.hmp.sales.common.util.RequestAuditContext;
import com.hmp.sales.feature.systemlog.event.SecurityAuditEvent;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.systemlog.service.SystemLogService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("SystemLogEventListener Unit Tests")
class SystemLogEventListenerTest {

    @Mock
    private SystemLogService systemLogService;

    @InjectMocks
    private SystemLogEventListener listener;

    @Test
    @DisplayName("onSystemAuditEvent - Chuyển tiếp SystemAuditEvent sang SystemLogService.recordAudit")
    void onSystemAuditEvent_delegatesToRecordAudit() {
        RequestAuditContext ctx = new RequestAuditContext(
                "192.168.1.10", "Mozilla/5.0", "Chrome 131 trên Windows 10", "POST", "/api/v1/manager/products");
        SystemAuditEvent event = new SystemAuditEvent(
                10L, "PRODUCT_CREATED", "PRODUCT", 100L, "Tạo sản phẩm", null, null, ctx);

        listener.onSystemAuditEvent(event);

        verify(systemLogService).recordAudit(event);
    }

    @Test
    @DisplayName("onSystemAuditEvent - Cô lập lỗi khi SystemLogService ném ngoại lệ sau commit")
    void onSystemAuditEvent_serviceThrows_doesNotPropagate() {
        SystemAuditEvent event = SystemAuditEvent.of(10L, "ORDER_CONFIRMED", "ORDER", 55L, "Xác nhận đơn");
        doThrow(new RuntimeException("DB connection lost")).when(systemLogService).recordAudit(event);

        assertThatCode(() -> listener.onSystemAuditEvent(event)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("onSecurityAuditEvent - Chuyển tiếp sang recordSecurity và cô lập lỗi khi DB lỗi")
    void onSecurityAuditEvent_delegatesAndIsolatesErrors() {
        SecurityAuditEvent event = SecurityAuditEvent.of(
                5L, "LOGIN_BLOCKED_LOCKED_ACCOUNT", "USER", 5L, "Chặn đăng nhập");
        doThrow(new RuntimeException("Timeout")).when(systemLogService).recordSecurity(event);

        assertThatCode(() -> listener.onSecurityAuditEvent(event)).doesNotThrowAnyException();
        verify(systemLogService).recordSecurity(event);
    }

    @Test
    @DisplayName("Event validation - Ném IllegalArgumentException nếu action rỗng")
    void eventValidation_blankAction_throwsException() {
        assertThatThrownBy(() -> SystemAuditEvent.of(1L, " ", "USER", 1L, "desc"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SecurityAuditEvent.of(1L, null, "USER", 1L, "desc"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
