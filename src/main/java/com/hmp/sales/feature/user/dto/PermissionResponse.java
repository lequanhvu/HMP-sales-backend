package com.hmp.sales.feature.user.dto;

import com.hmp.sales.feature.user.entity.Permission;

/**
 * Response DTO đại diện cho một quyền hạn trong danh mục hệ thống.
 *
 * @param id             định danh quyền hạn
 * @param permissionName mã quyền hạn (ví dụ: PRODUCT_PRICE_VIEW)
 * @param module         tên phân hệ nghiệp vụ (ví dụ: PRODUCT, ORDER)
 * @param apiPath        đường dẫn API áp dụng
 * @param method         phương thức HTTP
 * @param description    mô tả tiếng Việt ý nghĩa quyền hạn
 */
public record PermissionResponse(
        Integer id,
        String permissionName,
        String module,
        String apiPath,
        String method,
        String description) {

    /**
     * Chuyển đổi từ thực thể {@link Permission} sang {@link PermissionResponse}.
     *
     * @param permission thực thể quyền hạn
     * @return DTO thông tin quyền hạn
     */
    public static PermissionResponse fromEntity(Permission permission) {
        return new PermissionResponse(
                permission.getId(),
                permission.getPermissionName(),
                permission.getModule(),
                permission.getApiPath(),
                permission.getMethod(),
                permission.getDescription());
    }
}
