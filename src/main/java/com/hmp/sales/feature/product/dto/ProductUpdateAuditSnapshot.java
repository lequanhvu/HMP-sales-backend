package com.hmp.sales.feature.product.dto;

import com.hmp.sales.feature.product.entity.Product;

/**
 * Snapshot DTO lưu trữ thông tin cơ bản của sản phẩm khi cập nhật dùng cho nhật ký hệ thống ({@code PRODUCT_UPDATED}).
 *
 * @param productName     tên sản phẩm
 * @param description     mô tả sản phẩm
 * @param categoryId      ID danh mục
 * @param categoryName    tên danh mục
 * @param brandId         ID thương hiệu
 * @param brandName       tên thương hiệu
 * @param productTypeId   ID loại sản phẩm kỹ thuật
 * @param productTypeName tên loại sản phẩm kỹ thuật
 * @param status          trạng thái sản phẩm
 */
public record ProductUpdateAuditSnapshot(
        String productName,
        String description,
        Long categoryId,
        String categoryName,
        Long brandId,
        String brandName,
        Long productTypeId,
        String productTypeName,
        String status
) {

    /**
     * Tạo snapshot từ thực thể {@link Product}.
     *
     * @param product thực thể sản phẩm
     * @return {@link ProductUpdateAuditSnapshot}
     */
    public static ProductUpdateAuditSnapshot fromEntity(Product product) {
        if (product == null) {
            return null;
        }
        return new ProductUpdateAuditSnapshot(
                product.getProductName(),
                product.getDescription(),
                product.getCategory() != null ? product.getCategory().getId() : null,
                product.getCategory() != null ? product.getCategory().getCategoryName() : null,
                product.getBrand() != null ? product.getBrand().getId() : null,
                product.getBrand() != null ? product.getBrand().getBrandName() : null,
                product.getProductType() != null ? product.getProductType().getId() : null,
                product.getProductType() != null ? product.getProductType().getName() : null,
                product.getStatus() != null ? product.getStatus().name() : null
        );
    }
}
