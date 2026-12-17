package com.hmp.sales.feature.category.dto;

import com.hmp.sales.feature.category.entity.Category;

/**
 * Snapshot DTO lưu trữ thông tin cơ bản của danh mục dùng cho nhật ký hệ thống ({@code CATEGORY_CREATED}, {@code CATEGORY_UPDATED}).
 *
 * @param categoryId       ID danh mục
 * @param categoryName     tên danh mục
 * @param parentCategoryId ID danh mục cha ({@code null} nếu là danh mục gốc)
 * @param status           trạng thái danh mục
 */
public record CategoryAuditSnapshot(
        Long categoryId,
        String categoryName,
        Long parentCategoryId,
        String status
) {

    /**
     * Tạo snapshot từ thực thể {@link Category}.
     *
     * @param category thực thể danh mục
     * @return {@link CategoryAuditSnapshot}
     */
    public static CategoryAuditSnapshot fromEntity(Category category) {
        if (category == null) {
            return null;
        }
        return new CategoryAuditSnapshot(
                category.getId(),
                category.getCategoryName(),
                category.getParentCategory() != null ? category.getParentCategory().getId() : null,
                category.getStatus() != null ? category.getStatus().name() : null
        );
    }
}
