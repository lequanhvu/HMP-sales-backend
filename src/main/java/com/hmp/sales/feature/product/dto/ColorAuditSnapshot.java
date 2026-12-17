package com.hmp.sales.feature.product.dto;

import com.hmp.sales.feature.product.entity.Color;

/**
 * Snapshot DTO lưu trữ thông tin màu sắc dùng cho nhật ký hệ thống.
 *
 * @param colorName tên màu sắc
 * @param imageUrl  URL ảnh mẫu màu
 * @param status    trạng thái màu sắc
 */
public record ColorAuditSnapshot(
        String colorName,
        String imageUrl,
        String status
) {

    /**
     * Tạo snapshot từ thực thể {@link Color}.
     *
     * @param color thực thể màu sắc
     * @return {@link ColorAuditSnapshot}
     */
    public static ColorAuditSnapshot fromEntity(Color color) {
        if (color == null) {
            return null;
        }
        return new ColorAuditSnapshot(
                color.getColorName(),
                color.getImageUrl(),
                color.getStatus() != null ? color.getStatus().name() : null
        );
    }
}
