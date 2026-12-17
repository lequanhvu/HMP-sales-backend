package com.hmp.sales.feature.product.dto;

import com.hmp.sales.feature.product.entity.ProductImage;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Snapshot DTO lưu trữ bộ ảnh của sản phẩm (ảnh chính và danh sách ảnh phụ)
 * dùng cho nhật ký hệ thống khi tải lên hoặc xóa ảnh sản phẩm.
 *
 * @param primaryImageUrl    URL ảnh đại diện (có thể {@code null} nếu chưa có)
 * @param secondaryImageUrls danh sách URL các ảnh phụ theo thứ tự hiển thị
 */
public record ProductImageAuditSnapshot(
        String primaryImageUrl,
        List<String> secondaryImageUrls
) {

    /**
     * Tạo snapshot từ danh sách thực thể {@link ProductImage} còn hiệu lực của sản phẩm.
     *
     * @param images danh sách ảnh của sản phẩm
     * @return {@link ProductImageAuditSnapshot}
     */
    public static ProductImageAuditSnapshot fromImages(List<ProductImage> images) {
        if (images == null || images.isEmpty()) {
            return new ProductImageAuditSnapshot(null, Collections.emptyList());
        }
        String primary = images.stream()
                .filter(img -> img != null && !Boolean.TRUE.equals(img.getIsDeleted()) && Boolean.TRUE.equals(img.getIsPrimary()))
                .map(ProductImage::getImageUrl)
                .findFirst()
                .orElse(null);

        List<String> secondaries = images.stream()
                .filter(img -> img != null && !Boolean.TRUE.equals(img.getIsDeleted()) && !Boolean.TRUE.equals(img.getIsPrimary()))
                .sorted(Comparator.comparing(img -> img.getDisplayOrder() != null ? img.getDisplayOrder() : 0))
                .map(ProductImage::getImageUrl)
                .toList();

        return new ProductImageAuditSnapshot(primary, secondaries);
    }
}
