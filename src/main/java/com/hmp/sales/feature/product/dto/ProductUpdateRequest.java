package com.hmp.sales.feature.product.dto;

import jakarta.validation.constraints.Size;

/**
 * Request DTO để cập nhật thông tin cơ bản của sản phẩm.
 * Tất cả trường đều là tùy chọn (null = không thay đổi, trừ khi {@code clearBrand = true}).
 *
 * @param productName   tên sản phẩm mới (tùy chọn, tối đa 250 ký tự)
 * @param description   mô tả mới (tùy chọn)
 * @param brandId       ID thương hiệu mới (tùy chọn, null để giữ nguyên nếu {@code clearBrand} không bật)
 * @param categoryId    ID danh mục mới để chuyển sản phẩm sang (tùy chọn)
 * @param productTypeId ID loại sản phẩm kỹ thuật mới (tùy chọn, null để giữ nguyên)
 * @param clearBrand    cờ xóa thương hiệu khỏi sản phẩm (set {@code brand = null})
 */
public record ProductUpdateRequest(

        @Size(max = 250, message = "Tên sản phẩm không được vượt quá 250 ký tự.")
        String productName,

        String description,

        Long brandId,

        Long categoryId,

        Long productTypeId,

        Boolean clearBrand
) {
    /**
     * Constructor tương thích ngược cho các luồng không truyền clearBrand.
     */
    public ProductUpdateRequest(String productName, String description, Long brandId, Long categoryId, Long productTypeId) {
        this(productName, description, brandId, categoryId, productTypeId, false);
    }

    /**
     * Constructor tương thích ngược cho các luồng không truyền productTypeId và clearBrand.
     */
    public ProductUpdateRequest(String productName, String description, Long brandId, Long categoryId) {
        this(productName, description, brandId, categoryId, null, false);
    }
}
