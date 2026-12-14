package com.hmp.sales.feature.systemlog.dto;

import java.time.Instant;

/**
 * Chi tiết một bản ghi nhật ký hệ thống, gồm thông tin người thực hiện, ngữ cảnh kỹ thuật và dữ liệu thay đổi.
 *
 * @param logId        ID bản ghi
 * @param userId       ID người thực hiện ({@code null} nếu do hệ thống)
 * @param actorName    họ tên người thực hiện (truy xuất từ {@code user_id})
 * @param actorEmail   email người thực hiện (truy xuất từ {@code user_id})
 * @param actorRole    vai trò người thực hiện (VD: {@code ROLE_ADMIN})
 * @param activity     mã hành động
 * @param entityType   loại thực thể bị ảnh hưởng
 * @param entityId     ID thực thể bị ảnh hưởng
 * @param entityCode   mã hiển thị thực thể (VD: {@code #SP100})
 * @param description  mô tả hành động
 * @param oldValue     trạng thái trước thay đổi (đã loại bỏ dữ liệu nhạy cảm)
 * @param newValue     trạng thái sau thay đổi (đã loại bỏ dữ liệu nhạy cảm)
 * @param ipAddress    địa chỉ IP thực hiện hành động
 * @param deviceInfo   chuỗi thiết bị/trình duyệt đã phân tích
 * @param userAgent    chuỗi User-Agent gốc từ HTTP Request
 * @param httpMethod   phương thức HTTP (GET, POST, PUT, PATCH, DELETE)
 * @param endpoint     đường dẫn API được gọi
 * @param status       kết quả thực thi ({@code SUCCESS} hoặc {@code FAILED})
 * @param errorMessage thông báo lỗi nếu thất bại
 * @param createdAt    thời điểm ghi nhận
 */
public record SystemLogDetailResponse(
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
        String oldValue,
        String newValue,
        String ipAddress,
        String deviceInfo,
        String userAgent,
        String httpMethod,
        String endpoint,
        String status,
        String errorMessage,
        Instant createdAt
) {
    /**
     * Constructor tương thích ngược rút gọn (dành cho test cũ).
     */
    public SystemLogDetailResponse(Long logId, Long userId, String activity, String entityType, Long entityId,
                                   String description, String oldValue, String newValue,
                                   String ipAddress, Instant createdAt) {
        this(logId, userId, null, null, null, activity, entityType, entityId, null,
                description, oldValue, newValue, ipAddress, null, null, null, null, "SUCCESS", null, createdAt);
    }
}
