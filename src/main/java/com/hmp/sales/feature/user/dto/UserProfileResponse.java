package com.hmp.sales.feature.user.dto;

import com.hmp.sales.feature.user.entity.User;

import java.time.Instant;
import java.util.List;

/**
 * DTO phản hồi thông tin hồ sơ người dùng cá nhân (UserProfileResponse).
 *
 * @param userId      ID người dùng
 * @param fullName    họ và tên đầy đủ
 * @param email       địa chỉ email
 * @param phone       số điện thoại liên hệ
 * @param status      trạng thái tài khoản (ACTIVE, LOCKED)
 * @param role        mã vai trò (ADMIN, MANAGER, CUSTOMER)
 * @param createdAt   thời điểm tạo tài khoản
 * @param permissions danh sách tên quyền hạn hiện tại của vai trò
 */
public record UserProfileResponse(
        Long userId,
        String fullName,
        String email,
        String phone,
        String status,
        String role,
        Instant createdAt,
        List<String> permissions
) {
    /**
     * Constructor tương thích ngược cho 5 tham số.
     */
    public UserProfileResponse(Long userId, String fullName, String email, String phone, String status) {
        this(userId, fullName, email, phone, status, null, null, List.of());
    }

    /**
     * Constructor tương thích ngược cho 6 tham số.
     */
    public UserProfileResponse(Long userId, String fullName, String email, String phone, String status, String role) {
        this(userId, fullName, email, phone, status, role, null, List.of());
    }

    /**
     * Constructor tương thích ngược cho 7 tham số.
     */
    public UserProfileResponse(Long userId, String fullName, String email, String phone, String status, String role, Instant createdAt) {
        this(userId, fullName, email, phone, status, role, createdAt, List.of());
    }

    /**
     * Chuyển đổi từ thực thể {@link User} sang DTO {@link UserProfileResponse}.
     *
     * @param user thực thể người dùng
     * @return đối tượng phản hồi hồ sơ người dùng
     */
    public static UserProfileResponse fromEntity(User user) {
        return fromEntity(user, List.of());
    }

    /**
     * Chuyển đổi từ thực thể {@link User} sang DTO {@link UserProfileResponse} kèm danh sách quyền hạn.
     *
     * @param user        thực thể người dùng
     * @param permissions danh sách tên quyền hạn của vai trò
     * @return đối tượng phản hồi hồ sơ người dùng
     */
    public static UserProfileResponse fromEntity(User user, List<String> permissions) {
        if (user == null) {
            return null;
        }
        return new UserProfileResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getStatus() != null ? user.getStatus().name() : null,
                user.getRole() != null && user.getRole().getRoleCode() != null ? user.getRole().getRoleCode().name() : null,
                user.getCreatedAt(),
                permissions != null ? List.copyOf(permissions) : List.of()
        );
    }
}
