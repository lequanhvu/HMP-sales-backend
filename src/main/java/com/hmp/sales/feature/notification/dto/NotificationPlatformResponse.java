package com.hmp.sales.feature.notification.dto;

import com.hmp.sales.feature.notification.entity.NotificationPlatform;

import java.time.Instant;

/**
 * DTO phản hồi thông tin cấu hình một nền tảng thông báo.
 *
 * @param id          ID nền tảng
 * @param code        mã nền tảng (SMS, ZALO, EMAIL)
 * @param name        tên hiển thị tiếng Việt
 * @param description mô tả kênh thông báo
 * @param enabled     trạng thái bật (true) hoặc tắt (false)
 * @param updatedAt   thời điểm cập nhật gần nhất
 */
public record NotificationPlatformResponse(
        Long id,
        String code,
        String name,
        String description,
        boolean enabled,
        Instant updatedAt
) {
    /**
     * Chuyển đổi từ entity {@link NotificationPlatform} sang DTO.
     *
     * @param platform entity nguồn
     * @return DTO phản hồi
     */
    public static NotificationPlatformResponse fromEntity(NotificationPlatform platform) {
        return new NotificationPlatformResponse(
                platform.getId(),
                platform.getCode(),
                platform.getName(),
                platform.getDescription(),
                platform.isEnabled(),
                platform.getUpdatedAt()
        );
    }
}
