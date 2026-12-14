package com.hmp.sales.feature.systemlog.dto;

import java.time.Instant;

/**
 * Bản ghi nhật ký rút gọn trong danh sách tìm kiếm (khớp 9 cột màn hình Summary Admin).
 *
 * @param logId       ID bản ghi
 * @param userId      ID người thực hiện ({@code null} nếu do hệ thống)
 * @param actorName   họ tên người thực hiện (truy xuất từ {@code user_id}, {@code "Hệ thống"} nếu null)
 * @param actorEmail  email người thực hiện (truy xuất từ {@code user_id})
 * @param actorRole   vai trò người thực hiện (VD: {@code ROLE_ADMIN}, {@code ROLE_MANAGER}, {@code SYSTEM})
 * @param activity    mã hành động
 * @param entityType  loại thực thể bị ảnh hưởng
 * @param entityId    ID thực thể bị ảnh hưởng
 * @param entityCode  mã hiển thị thực thể (VD: {@code #DH105}, {@code #SP100})
 * @param description mô tả hành động
 * @param deviceInfo  chuỗi thiết bị/trình duyệt đã phân tích
 * @param ipAddress   địa chỉ IP thực hiện hành động ({@code null} nếu không xác định)
 * @param status      kết quả thực thi ({@code SUCCESS} hoặc {@code FAILED})
 * @param createdAt   thời điểm ghi nhận
 */
public record SystemLogSummaryResponse(
        Long logId,
        Long userId,
        String actorName,
        String actorEmail,
        String actorRole,
        String activity,
        String entityType,
        Long entityId,
        String entityCode,
        String description,
        String deviceInfo,
        String ipAddress,
        String status,
        Instant createdAt
) {
    /**
     * Constructor tương thích ngược rút gọn (dành cho test cũ).
     */
    public SystemLogSummaryResponse(Long logId, Long userId, String activity, String description,
                                    String ipAddress, Instant createdAt) {
        this(logId, userId, null, null, null, activity, null, null, null,
                description, null, ipAddress, "SUCCESS", createdAt);
    }
}
