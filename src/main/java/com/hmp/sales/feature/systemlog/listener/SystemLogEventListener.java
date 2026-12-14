package com.hmp.sales.feature.systemlog.listener;

import com.hmp.sales.feature.systemlog.event.SecurityAuditEvent;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.systemlog.service.SystemLogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Listener lắng nghe các sự kiện kiểm toán hệ thống ({@link SystemAuditEvent}, {@link SecurityAuditEvent})
 * và chuyển tiếp sang {@link SystemLogService} để lưu vào bảng {@code system_logs}.
 * <p>
 * Mọi lỗi phát sinh trong quá trình ghi nhật ký (bao gồm lỗi commit của giao dịch {@code REQUIRES_NEW})
 * đều được bắt gọn và ghi cảnh báo kỹ thuật, bảo đảm không bao giờ làm hỏng nghiệp vụ chính.
 */
@Component
public class SystemLogEventListener {

    private static final Logger log = LoggerFactory.getLogger(SystemLogEventListener.class);

    private final SystemLogService systemLogService;

    /**
     * Khởi tạo listener với service lưu trữ nhật ký hệ thống.
     *
     * @param systemLogService service ghi nhật ký
     */
    public SystemLogEventListener(SystemLogService systemLogService) {
        this.systemLogService = systemLogService;
    }

    /**
     * Xử lý sự kiện kiểm toán nghiệp vụ/quản trị sau khi giao dịch chính đã commit thành công.
     *
     * @param event sự kiện kiểm toán nghiệp vụ
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSystemAuditEvent(SystemAuditEvent event) {
        if (event == null) {
            return;
        }
        try {
            systemLogService.recordAudit(event);
        } catch (Exception e) {
            log.warn("[SystemLog] Không ghi được nhật ký sau commit action={} entity={}:{}: {}",
                    event.action(), event.entityType(), event.entityId(), e.getMessage());
        }
    }

    /**
     * Xử lý sự kiện cảnh báo bảo mật ngay tại thời điểm phát sự kiện trong giao dịch độc lập.
     *
     * @param event sự kiện bảo mật
     */
    @EventListener
    public void onSecurityAuditEvent(SecurityAuditEvent event) {
        if (event == null) {
            return;
        }
        try {
            systemLogService.recordSecurity(event);
        } catch (Exception e) {
            log.warn("[SystemLog] Không ghi được sự kiện bảo mật action={} entity={}:{}: {}",
                    event.action(), event.entityType(), event.entityId(), e.getMessage());
        }
    }
}
