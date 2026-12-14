package com.hmp.sales.feature.systemlog.event;

import com.hmp.sales.common.util.RequestAuditContext;

/**
 * Sự kiện Spring Application Event ghi nhận cảnh báo an ninh/bảo mật vào {@code system_logs}.
 * <p>
 * Dùng cho các sự kiện bảo mật xảy ra trước khi giao dịch chính có thể bị rollback
 * (như chặn đăng nhập tài khoản bị khóa, phát hiện tái sử dụng refresh token).
 *
 * @param actorId     ID người dùng liên quan ({@code null} nếu không xác định)
 * @param action      mã hành động bảo mật (bắt buộc, không rỗng)
 * @param entityType  loại thực thể liên quan
 * @param entityId    ID thực thể liên quan
 * @param description mô tả sự kiện bảo mật bằng tiếng Việt
 * @param context     ngữ cảnh HTTP request (IP, User-Agent, DeviceInfo, HttpMethod, Endpoint)
 */
public record SecurityAuditEvent(
        Long actorId,
        String action,
        String entityType,
        Long entityId,
        String description,
        RequestAuditContext context
) {

    /**
     * Kiểm tra tính hợp lệ cơ bản của mã hành động bảo mật.
     */
    public SecurityAuditEvent {
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("Mã hành động (action) của SecurityAuditEvent không được để trống.");
        }
    }

    /**
     * Tạo sự kiện bảo mật và tự động thu thập ngữ cảnh HTTP hiện tại.
     *
     * @param actorId     ID người dùng liên quan
     * @param action      mã hành động bảo mật
     * @param entityType  loại thực thể liên quan
     * @param entityId    ID thực thể liên quan
     * @param description mô tả chi tiết
     * @return {@link SecurityAuditEvent} mới
     */
    public static SecurityAuditEvent of(Long actorId, String action, String entityType,
                                        Long entityId, String description) {
        return new SecurityAuditEvent(
                actorId, action, entityType, entityId, description, RequestAuditContext.captureCurrent());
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
