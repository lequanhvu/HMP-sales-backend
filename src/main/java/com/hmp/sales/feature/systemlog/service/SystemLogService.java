package com.hmp.sales.feature.systemlog.service;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.feature.systemlog.dto.SystemLogDetailResponse;
import com.hmp.sales.feature.systemlog.dto.SystemLogSearchRequest;
import com.hmp.sales.feature.systemlog.dto.SystemLogSummaryResponse;
import com.hmp.sales.feature.systemlog.event.SecurityAuditEvent;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import org.springframework.data.domain.Page;

/**
 * Service ghi và tra cứu nhật ký nghiệp vụ quan trọng trong bảng {@code system_logs}.
 * <p>
 * Các module nghiệp vụ bên ngoài phát {@link SystemAuditEvent} hoặc {@link SecurityAuditEvent}
 * thông qua {@code ApplicationEventPublisher}. {@code SystemLogEventListener} lắng nghe và gọi
 * service này trong giao dịch độc lập ({@code Propagation.REQUIRES_NEW}).
 */
public interface SystemLogService {

    /**
     * Lưu sự kiện kiểm toán nghiệp vụ/quản trị (đã commit thành công) trong giao dịch độc lập.
     *
     * @param event sự kiện kiểm toán nghiệp vụ
     */
    void recordAudit(SystemAuditEvent event);

    /**
     * Lưu sự kiện cảnh báo bảo mật trong giao dịch độc lập.
     *
     * @param event sự kiện bảo mật
     */
    void recordSecurity(SecurityAuditEvent event);

    /**
     * Ghi nhật ký một hành động quản trị đơn giản trong giao dịch độc lập ({@code REQUIRES_NEW}).
     *
     * @param actorId     ID người dùng thực hiện hành động (null nếu là hệ thống)
     * @param action      mã hành động
     * @param entityType  loại thực thể bị ảnh hưởng
     * @param entityId    ID thực thể bị ảnh hưởng
     * @param description mô tả bằng tiếng Việt về hành động
     */
    void log(Long actorId, String action, String entityType, Long entityId, String description);

    /**
     * Ghi nhật ký một hành động quản trị đơn giản kèm địa chỉ IP trong giao dịch độc lập ({@code REQUIRES_NEW}).
     *
     * @param actorId     ID người dùng thực hiện hành động
     * @param action      mã hành động
     * @param entityType  loại thực thể bị ảnh hưởng
     * @param entityId    ID thực thể bị ảnh hưởng
     * @param description mô tả bằng tiếng Việt
     * @param ipAddress   địa chỉ IP của client
     */
    void log(Long actorId, String action, String entityType, Long entityId, String description, String ipAddress);

    /**
     * Ghi nhật ký hành động có trước/sau state trong giao dịch độc lập ({@code REQUIRES_NEW}).
     *
     * @param actorId     ID người dùng thực hiện hành động
     * @param action      mã hành động
     * @param entityType  loại thực thể bị ảnh hưởng
     * @param entityId    ID thực thể bị ảnh hưởng
     * @param description mô tả hành động
     * @param oldValue    giá trị trước khi thay đổi
     * @param newValue    giá trị sau khi thay đổi
     */
    void logWithChange(Long actorId, String action, String entityType, Long entityId,
                       String description, String oldValue, String newValue);

    /**
     * Ghi nhật ký hành động có trước/sau state kèm địa chỉ IP trong giao dịch độc lập ({@code REQUIRES_NEW}).
     *
     * @param actorId     ID người dùng thực hiện hành động
     * @param action      mã hành động
     * @param entityType  loại thực thể bị ảnh hưởng
     * @param entityId    ID thực thể bị ảnh hưởng
     * @param description mô tả hành động
     * @param oldValue    giá trị trước khi thay đổi
     * @param newValue    giá trị sau khi thay đổi
     * @param ipAddress   địa chỉ IP của client
     */
    void logWithChange(Long actorId, String action, String entityType, Long entityId,
                       String description, String oldValue, String newValue, String ipAddress);

    /**
     * Ghi nhật ký sự kiện bảo mật trong một giao dịch riêng ({@code REQUIRES_NEW}).
     *
     * @param actorId     ID người dùng liên quan
     * @param action      mã hành động
     * @param entityType  loại thực thể liên quan
     * @param entityId    ID thực thể liên quan
     * @param description mô tả bằng tiếng Việt
     */
    void logSecurityEvent(Long actorId, String action, String entityType, Long entityId, String description);

    /**
     * Ghi nhật ký sự kiện bảo mật kèm địa chỉ IP trong một giao dịch riêng ({@code REQUIRES_NEW}).
     *
     * @param actorId     ID người dùng liên quan
     * @param action      mã hành động
     * @param entityType  loại thực thể liên quan
     * @param entityId    ID thực thể liên quan
     * @param description mô tả bằng tiếng Việt
     * @param ipAddress   địa chỉ IP của client
     */
    void logSecurityEvent(Long actorId, String action, String entityType, Long entityId,
                          String description, String ipAddress);

    /**
     * Tìm kiếm nhật ký hệ thống theo bộ lọc, sắp xếp mới nhất lên đầu.
     *
     * @param filter bộ lọc tìm kiếm (có thể null)
     * @param page   chỉ số trang (0-indexed)
     * @param size   số bản ghi mỗi trang
     * @return trang kết quả dạng rút gọn
     * @throws BusinessRuleException nếu bộ lọc không hợp lệ
     */
    Page<SystemLogSummaryResponse> search(SystemLogSearchRequest filter, int page, int size);

    /**
     * Lấy chi tiết một bản ghi nhật ký.
     *
     * @param logId ID bản ghi nhật ký
     * @return chi tiết bản ghi
     * @throws ResourceNotFoundException nếu không tồn tại
     */
    SystemLogDetailResponse getById(Long logId);
}
