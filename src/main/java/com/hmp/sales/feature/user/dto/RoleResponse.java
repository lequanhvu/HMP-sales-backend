package com.hmp.sales.feature.user.dto;

import com.hmp.sales.feature.user.entity.Role;
import com.hmp.sales.feature.user.entity.RoleCode;

/**
 * Response DTO đại diện cho thông tin một vai trò người dùng trong hệ thống.
 *
 * @param id          định danh vai trò
 * @param roleCode    mã vai trò (ADMIN, MANAGER, CUSTOMER)
 * @param roleName    tên hiển thị của vai trò
 * @param description mô tả vai trò
 */
public record RoleResponse(
        Integer id,
        RoleCode roleCode,
        String roleName,
        String description) {

    /**
     * Chuyển đổi từ thực thể {@link Role} sang {@link RoleResponse}.
     *
     * @param role thực thể vai trò
     * @return DTO thông tin vai trò
     */
    public static RoleResponse fromEntity(Role role) {
        return new RoleResponse(
                role.getId(),
                role.getRoleCode(),
                role.getRoleName(),
                role.getDescription());
    }
}
