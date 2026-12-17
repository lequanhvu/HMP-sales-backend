package com.hmp.sales.feature.user.dto;

import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.feature.user.entity.User;

/**
 * Snapshot DTO lưu trữ thông tin hồ sơ cá nhân người dùng (đã che số điện thoại)
 * dùng cho nhật ký hệ thống khi cập nhật thông tin cá nhân ({@code USER_PROFILE_UPDATED}, {@code USER_PHONE_CHANGED}).
 *
 * @param fullName họ và tên người dùng
 * @param phone    số điện thoại đã được che
 */
public record UserProfileAuditSnapshot(
        String fullName,
        String phone
) {

    /**
     * Tạo snapshot từ thực thể {@link User}.
     *
     * @param user thực thể người dùng
     * @return {@link UserProfileAuditSnapshot}
     */
    public static UserProfileAuditSnapshot fromEntity(User user) {
        if (user == null) {
            return null;
        }
        return new UserProfileAuditSnapshot(
                user.getFullName(),
                AuditValueUtils.maskPhone(user.getPhone())
        );
    }
}
