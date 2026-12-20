package com.hmp.sales.feature.notification.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * DTO yêu cầu cập nhật trạng thái hoặc thông tin nền tảng thông báo.
 *
 * @param enabled     trạng thái mới (true = mở, false = đóng)
 * @param name        tên hiển thị tiếng Việt (tùy chọn)
 * @param description mô tả (tùy chọn)
 */
public record NotificationPlatformUpdateRequest(
        @NotNull(message = "Trạng thái bật/tắt không được để trống")
        Boolean enabled,

        @Size(max = 100, message = "Tên nền tảng không được vượt quá 100 ký tự")
        String name,

        @Size(max = 500, message = "Mô tả không được vượt quá 500 ký tự")
        String description
) {
}
