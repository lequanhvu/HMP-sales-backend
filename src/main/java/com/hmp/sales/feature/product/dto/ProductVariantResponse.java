package com.hmp.sales.feature.product.dto;

import com.hmp.sales.feature.product.entity.ProductVariant;
import com.hmp.sales.feature.product.entity.VariantStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Response DTO chứa thông tin chi tiết một biến thể sản phẩm kèm danh sách màu sắc
 * và bảng giá theo từng đơn vị tính (có thể null nếu caller thiếu quyền {@code PRODUCT_PRICE_VIEW}).
 *
 * @param id          ID biến thể
 * @param variantCode mã biến thể nội bộ
 * @param variantName tên biến thể hiển thị
 * @param typeValue   loại sóng/loại sản phẩm
 * @param thickness   độ dày tôn (mm)
 * @param width       khổ rộng tôn (mm hoặc m)
 * @param status      trạng thái biến thể
 * @param colors      danh sách tên màu sắc liên kết
 * @param prices      bảng giá theo đơn vị tính (null khi thiếu quyền PRODUCT_PRICE_VIEW)
 */
public record ProductVariantResponse(
        Long id,
        String variantCode,
        String variantName,
        String typeValue,
        BigDecimal thickness,
        BigDecimal width,
        VariantStatus status,
        List<String> colors,
        List<ProductPriceResponse> prices
) {

    /**
     * Constructor tương thích ngược cho các bài kiểm thử hoặc luồng không truyền tham số width.
     *
     * @param id          ID biến thể
     * @param variantCode mã biến thể nội bộ
     * @param variantName tên biến thể hiển thị
     * @param typeValue   loại sóng/loại sản phẩm
     * @param thickness   độ dày tôn (mm)
     * @param status      trạng thái biến thể
     * @param colors      danh sách tên màu sắc liên kết
     * @param prices      bảng giá theo đơn vị tính
     */
    public ProductVariantResponse(Long id, String variantCode, String variantName, String typeValue,
                                  BigDecimal thickness, VariantStatus status, List<String> colors,
                                  List<ProductPriceResponse> prices) {
        this(id, variantCode, variantName, typeValue, thickness, null, status, colors, prices);
    }

    /**
     * Chuyển đổi từ entity {@link ProductVariant} sang DTO với giá đã được kiểm soát quyền.
     *
     * @param variant      entity biến thể
     * @param priceVisible true nếu caller có quyền PRODUCT_PRICE_VIEW
     * @return ProductVariantResponse với giá được che giấu nếu thiếu quyền
     */
    public static ProductVariantResponse fromEntity(ProductVariant variant, boolean priceVisible) {
        List<String> colorNames = variant.getColors().stream()
                .filter(pc -> !pc.getIsDeleted())
                .map(pc -> pc.getColor().getColorName())
                .collect(Collectors.toList());

        List<ProductPriceResponse> priceList = null;
        if (priceVisible) {
            priceList = variant.getPrices().stream()
                    .filter(pp -> !Boolean.TRUE.equals(pp.getIsDeleted()) && pp.getUnit() != null)
                    .map(ProductPriceResponse::fromEntity)
                    .collect(Collectors.toList());
        }

        return new ProductVariantResponse(
                variant.getId(),
                variant.getVariantCode(),
                variant.getVariantName(),
                variant.getTypeValue(),
                variant.getThickness(),
                variant.getWidth(),
                variant.getStatus(),
                colorNames,
                priceList
        );
    }
}
