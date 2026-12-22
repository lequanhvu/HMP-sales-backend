package com.hmp.sales.feature.product.dto;

import com.hmp.sales.feature.product.entity.ProductPrice;

/**
 * Response DTO chứa thông tin đơn giá của biến thể theo từng đơn vị tính.
 *
 * @param unitId   ID đơn vị tính
 * @param unitName tên đơn vị tính hiển thị (ví dụ: m, tấm, cái)
 * @param price    đơn giá niêm yết (VNĐ)
 */
public record ProductPriceResponse(
        Long unitId,
        String unitName,
        Integer price
) {

    /**
     * Chuyển đổi từ entity {@link ProductPrice} sang DTO phản hồi.
     *
     * @param productPrice entity giá biến thể theo đơn vị tính
     * @return DTO {@link ProductPriceResponse}
     */
    public static ProductPriceResponse fromEntity(ProductPrice productPrice) {
        return new ProductPriceResponse(
                productPrice.getUnit().getId(),
                productPrice.getUnit().getUnitName(),
                productPrice.getPrice()
        );
    }
}
