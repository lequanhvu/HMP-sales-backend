package com.hmp.sales.feature.product.dto;

import com.hmp.sales.feature.product.entity.FeaturedProduct;

/**
 * Snapshot DTO lưu trữ thông tin sản phẩm nổi bật dùng cho nhật ký hệ thống.
 *
 * @param productId    ID sản phẩm
 * @param productName  tên sản phẩm
 * @param displayOrder thứ tự hiển thị
 * @param status       trạng thái nổi bật
 */
public record FeaturedProductAuditSnapshot(
        Long productId,
        String productName,
        Integer displayOrder,
        String status
) {

    /**
     * Tạo snapshot từ thực thể {@link FeaturedProduct}.
     *
     * @param featuredProduct thực thể sản phẩm nổi bật
     * @return {@link FeaturedProductAuditSnapshot}
     */
    public static FeaturedProductAuditSnapshot fromEntity(FeaturedProduct featuredProduct) {
        if (featuredProduct == null) {
            return null;
        }
        return new FeaturedProductAuditSnapshot(
                featuredProduct.getProduct() != null ? featuredProduct.getProduct().getId() : null,
                featuredProduct.getProduct() != null ? featuredProduct.getProduct().getProductName() : null,
                featuredProduct.getDisplayOrder(),
                featuredProduct.getStatus() != null ? featuredProduct.getStatus().name() : null
        );
    }
}
