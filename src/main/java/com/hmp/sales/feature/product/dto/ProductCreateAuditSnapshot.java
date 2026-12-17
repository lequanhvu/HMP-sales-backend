package com.hmp.sales.feature.product.dto;

import com.hmp.sales.feature.product.entity.Product;
import com.hmp.sales.feature.product.entity.ProductImage;
import com.hmp.sales.feature.product.entity.ProductVariant;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Snapshot DTO lưu trữ trạng thái khởi tạo của sản phẩm mới dùng cho nhật ký hệ thống ({@code PRODUCT_CREATED}).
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
 * @param variantsCount   số lượng biến thể được khởi tạo
 * @param variants        danh sách snapshot các biến thể khởi tạo
 * @param imageUrls       danh sách URL ảnh sản phẩm
 */
public record ProductCreateAuditSnapshot(
        String productName,
        String description,
        Long categoryId,
        String categoryName,
        Long brandId,
        String brandName,
        Long productTypeId,
        String productTypeName,
        String status,
        Integer variantsCount,
        List<ProductVariantAuditSnapshot> variants,
        List<String> imageUrls
) {

    /**
     * Tạo snapshot từ thực thể {@link Product} sau khi đã lưu đầy đủ biến thể và hình ảnh.
     *
     * @param product thực thể sản phẩm
     * @return {@link ProductCreateAuditSnapshot}
     */
    public static ProductCreateAuditSnapshot fromEntity(Product product) {
        if (product == null) {
            return null;
        }
        return from(product, product.getVariants(), product.getImages());
    }

    /**
     * Tạo snapshot từ thực thể {@link Product} cùng danh sách biến thể và hình ảnh đã lưu.
     *
     * @param product  thực thể sản phẩm
     * @param variants danh sách biến thể đã lưu
     * @param images   danh sách hình ảnh đã lưu
     * @return {@link ProductCreateAuditSnapshot}
     */
    public static ProductCreateAuditSnapshot from(Product product, List<ProductVariant> variants, List<ProductImage> images) {
        if (product == null) {
            return null;
        }
        List<ProductVariantAuditSnapshot> variantSnapshots = variants == null
                ? Collections.emptyList()
                : variants.stream()
                .filter(v -> v != null && !Boolean.TRUE.equals(v.getIsDeleted()))
                .map(ProductVariantAuditSnapshot::fromEntity)
                .toList();

        List<String> urls = images == null
                ? Collections.emptyList()
                : images.stream()
                .filter(img -> img != null && !Boolean.TRUE.equals(img.getIsDeleted()))
                .sorted(Comparator.comparing((ProductImage img) -> !Boolean.TRUE.equals(img.getIsPrimary()))
                        .thenComparing(img -> img.getDisplayOrder() != null ? img.getDisplayOrder() : 0))
                .map(ProductImage::getImageUrl)
                .toList();

        return new ProductCreateAuditSnapshot(
                product.getProductName(),
                product.getDescription(),
                product.getCategory() != null ? product.getCategory().getId() : null,
                product.getCategory() != null ? product.getCategory().getCategoryName() : null,
                product.getBrand() != null ? product.getBrand().getId() : null,
                product.getBrand() != null ? product.getBrand().getBrandName() : null,
                product.getProductType() != null ? product.getProductType().getId() : null,
                product.getProductType() != null ? product.getProductType().getName() : null,
                product.getStatus() != null ? product.getStatus().name() : null,
                variantSnapshots.size(),
                variantSnapshots,
                urls
        );
    }
}
