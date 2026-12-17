package com.hmp.sales.feature.category.dto;

import com.hmp.sales.feature.category.entity.Category;
import com.hmp.sales.feature.product.entity.Product;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Snapshot DTO lưu trữ cấu trúc cây thư mục và danh sách sản phẩm tính từ danh mục gốc bị xóa hoặc khóa.
 *
 * @param categoryId   ID danh mục
 * @param categoryName tên danh mục
 * @param status       trạng thái danh mục
 * @param products     danh sách sản phẩm trực thuộc danh mục này
 * @param children     danh sách danh mục con đệ quy bên dưới
 */
public record CategoryTreeAuditSnapshot(
        Long categoryId,
        String categoryName,
        String status,
        List<ProductNode> products,
        List<CategoryTreeAuditSnapshot> children
) {

    /**
     * Thông tin tóm tắt sản phẩm nằm trong nút danh mục.
     *
     * @param productId   ID sản phẩm
     * @param productName tên sản phẩm
     * @param status      trạng thái sản phẩm
     */
    public record ProductNode(
            Long productId,
            String productName,
            String status
    ) {
    }

    /**
     * Dựng cây snapshot bắt đầu từ {@code root} dựa trên tập danh mục và sản phẩm thuộc nhánh cây đó.
     *
     * @param root                    danh mục gốc của nhánh bị thao tác
     * @param subtreeCategories       danh sách tất cả danh mục trong nhánh (bao gồm {@code root})
     * @param subtreeProducts         danh sách tất cả sản phẩm thuộc nhánh
     * @param overrideCategoryStatus  trạng thái ghi đè cho danh mục sau khi thao tác ({@code null} để giữ nguyên)
     * @param overrideProductStatus   trạng thái ghi đè cho sản phẩm sau khi thao tác ({@code null} để giữ nguyên)
     * @return {@link CategoryTreeAuditSnapshot}
     */
    public static CategoryTreeAuditSnapshot buildTree(
            Category root,
            List<Category> subtreeCategories,
            List<Product> subtreeProducts,
            String overrideCategoryStatus,
            String overrideProductStatus
    ) {
        if (root == null) {
            return null;
        }

        Map<Long, List<Category>> childrenByParent = new LinkedHashMap<>();
        if (subtreeCategories != null) {
            for (Category c : subtreeCategories) {
                if (c == null || c.getId() == null || c.getId().equals(root.getId())) {
                    continue;
                }
                Long parentId = c.getParentCategory() != null ? c.getParentCategory().getId() : null;
                if (parentId != null) {
                    childrenByParent.computeIfAbsent(parentId, k -> new ArrayList<>()).add(c);
                }
            }
        }

        Map<Long, List<ProductNode>> productsByCategory = new LinkedHashMap<>();
        if (subtreeProducts != null) {
            for (Product p : subtreeProducts) {
                if (p == null || p.getCategory() == null) {
                    continue;
                }
                String pStatus = overrideProductStatus != null
                        ? overrideProductStatus
                        : (p.getStatus() != null ? p.getStatus().name() : null);
                productsByCategory.computeIfAbsent(p.getCategory().getId(), k -> new ArrayList<>())
                        .add(new ProductNode(p.getId(), p.getProductName(), pStatus));
            }
        }

        return buildNode(root, childrenByParent, productsByCategory, overrideCategoryStatus);
    }

    private static CategoryTreeAuditSnapshot buildNode(
            Category current,
            Map<Long, List<Category>> childrenByParent,
            Map<Long, List<ProductNode>> productsByCategory,
            String overrideCategoryStatus
    ) {
        String cStatus = overrideCategoryStatus != null
                ? overrideCategoryStatus
                : (current.getStatus() != null ? current.getStatus().name() : null);

        List<ProductNode> nodeProducts = productsByCategory.getOrDefault(current.getId(), Collections.emptyList());
        List<Category> directChildren = childrenByParent.getOrDefault(current.getId(), Collections.emptyList());
        directChildren.sort(Comparator.comparing(Category::getId, Comparator.nullsLast(Long::compareTo)));

        List<CategoryTreeAuditSnapshot> childSnapshots = directChildren.stream()
                .map(child -> buildNode(child, childrenByParent, productsByCategory, overrideCategoryStatus))
                .toList();

        return new CategoryTreeAuditSnapshot(
                current.getId(),
                current.getCategoryName(),
                cStatus,
                nodeProducts,
                childSnapshots
        );
    }
}
