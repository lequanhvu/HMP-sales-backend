package com.hmp.sales.feature.product.dto;

import com.hmp.sales.feature.product.entity.ProductVariant;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Snapshot DTO lưu trữ trạng thái đầy đủ của biến thể sản phẩm dùng cho nhật ký hệ thống ({@code system_logs}).
 *
 * @param variantCode mã biến thể nội bộ
 * @param variantName tên biến thể hiển thị
 * @param typeValue   loại sóng/loại sản phẩm
 * @param thickness   độ dày tôn (mm)
 * @param width       khổ rộng tôn (m)
 * @param status      trạng thái biến thể
 * @param colors      danh sách tên màu sắc liên kết
 * @param prices      bảng giá theo tên đơn vị tính (VND)
 */
public record ProductVariantAuditSnapshot(
        String variantCode,
        String variantName,
        String typeValue,
        BigDecimal thickness,
        BigDecimal width,
        String status,
        List<String> colors,
        Map<String, Integer> prices
) {

    /**
     * Tạo snapshot từ thực thể {@link ProductVariant}.
     *
     * @param variant thực thể biến thể cần chụp trạng thái
     * @return {@link ProductVariantAuditSnapshot}
     */
    public static ProductVariantAuditSnapshot fromEntity(ProductVariant variant) {
        if (variant == null) {
            return null;
        }
        List<String> colorNames = variant.getColors() == null
                ? Collections.emptyList()
                : variant.getColors().stream()
                .filter(pc -> pc != null && !Boolean.TRUE.equals(pc.getIsDeleted()) && pc.getColor() != null)
                .map(pc -> pc.getColor().getColorName())
                .sorted()
                .toList();

        Map<String, Integer> priceMap = new TreeMap<>();
        if (variant.getPrices() != null) {
            variant.getPrices().stream()
                    .filter(pp -> pp != null && !Boolean.TRUE.equals(pp.getIsDeleted()) && pp.getUnit() != null)
                    .forEach(pp -> priceMap.put(pp.getUnit().getUnitName(), pp.getPrice()));
        }

        return new ProductVariantAuditSnapshot(
                variant.getVariantCode(),
                variant.getVariantName(),
                variant.getTypeValue(),
                variant.getThickness(),
                variant.getWidth(),
                variant.getStatus() != null ? variant.getStatus().name() : null,
                colorNames,
                priceMap
        );
    }
}
