package com.hmp.sales.feature.systemlog.event;

import com.hmp.sales.common.util.RequestAuditContext;

/**
 * Sự kiện Spring Application Event ghi nhận hành động quản trị hoặc nghiệp vụ quan trọng vào {@code system_logs}.
 * <p>
 * Sự kiện được {@code SystemLogEventListener} xử lý sau khi giao dịch nghiệp vụ chính commit thành công
 * ({@code TransactionPhase.AFTER_COMMIT}) trong một giao dịch độc lập ({@code Propagation.REQUIRES_NEW}).
 * Ngữ cảnh HTTP ({@link RequestAuditContext}) được trích xuất ngay tại thời điểm phát sự kiện trên HTTP thread.
 *
 * @param actorId     ID người dùng thực hiện hành động ({@code null} nếu do hệ thống)
 * @param action      mã hành động (bắt buộc, không rỗng)
 * @param entityType  loại thực thể bị ảnh hưởng
 * @param entityId    ID thực thể bị ảnh hưởng
 * @param description mô tả hành động bằng tiếng Việt
 * @param oldValue    trạng thái trước thay đổi (JSON ngắn hoặc mô tả, đã che dữ liệu nhạy cảm)
 * @param newValue    trạng thái sau thay đổi (JSON ngắn hoặc mô tả, đã che dữ liệu nhạy cảm)
 * @param context     ngữ cảnh HTTP request (IP, User-Agent, DeviceInfo, HttpMethod, Endpoint)
 */
public record SystemAuditEvent(
        Long actorId,
        String action,
        String entityType,
        Long entityId,
        String description,
        String oldValue,
        String newValue,
        RequestAuditContext context
) {

    /**
     * Kiểm tra tính hợp lệ cơ bản của mã hành động khi khởi tạo sự kiện.
     */
    public SystemAuditEvent {
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("Mã hành động (action) của SystemAuditEvent không được để trống.");
        }
    }

    /**
     * Tạo sự kiện kiểm toán đơn giản (không kèm trước/sau state), tự động thu thập ngữ cảnh HTTP hiện tại.
     *
     * @param actorId     ID người thực hiện
     * @param action      mã hành động
     * @param entityType  loại thực thể
     * @param entityId    ID thực thể
     * @param description mô tả hành động
     * @return {@link SystemAuditEvent} mới
     */
    public static SystemAuditEvent of(Long actorId, String action, String entityType,
                                      Long entityId, String description) {
        return new SystemAuditEvent(
                actorId, action, entityType, entityId, description,
                null, null, RequestAuditContext.captureCurrent());
    }

    /**
     * Tạo sự kiện kiểm toán kèm dữ liệu trước/sau thay đổi, tự động thu thập ngữ cảnh HTTP hiện tại.
     *
     * @param actorId     ID người thực hiện
     * @param action      mã hành động
     * @param entityType  loại thực thể
     * @param entityId    ID thực thể
     * @param description mô tả hành động
     * @param oldValue    trạng thái trước thay đổi
     * @param newValue    trạng thái sau thay đổi
     * @return {@link SystemAuditEvent} mới
     */
    public static SystemAuditEvent withChange(Long actorId, String action, String entityType,
                                              Long entityId, String description,
                                              String oldValue, String newValue) {
        return new SystemAuditEvent(
                actorId, action, entityType, entityId, description,
                oldValue, newValue, RequestAuditContext.captureCurrent());
    }

    /**
     * Lấy địa chỉ IP từ ngữ cảnh (tiện ích cho kiểm thử và tương thích).
     *
     * @return địa chỉ IP hoặc {@code null}
     */
    public String ipAddress() {
        return context != null ? context.ipAddress() : null;
    }
}
