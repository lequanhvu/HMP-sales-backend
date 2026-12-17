package com.hmp.sales.feature.user.dto;

import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.feature.user.entity.User;

/**
 * Snapshot DTO lưu trữ thông tin tài khoản người dùng (đã che email)
 * dùng cho nhật ký hệ thống khi đăng ký khách hàng lần đầu hoặc quản trị tài khoản.
 *
 * @param userId   ID người dùng
 * @param fullName họ và tên
 * @param email    email đã được che
 * @param role     mã vai trò
 * @param status   trạng thái tài khoản
 */
public record UserAuditSnapshot(
        Long userId,
        String fullName,
        String email,
        String role,
        String status
) {

    /**
     * Tạo snapshot từ thực thể {@link User}.
     *
     * @param user thực thể người dùng
     * @return {@link UserAuditSnapshot}
     */
    public static UserAuditSnapshot fromEntity(User user) {
        if (user == null) {
            return null;
        }
        String roleCode = (user.getRole() != null && user.getRole().getRoleCode() != null)
                ? user.getRole().getRoleCode().name()
                : null;
        return new UserAuditSnapshot(
                user.getId(),
                user.getFullName(),
                AuditValueUtils.maskEmail(user.getEmail()),
                roleCode,
                user.getStatus() != null ? user.getStatus().name() : null
        );
    }
}
