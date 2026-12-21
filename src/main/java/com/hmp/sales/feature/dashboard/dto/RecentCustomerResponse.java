package com.hmp.sales.feature.dashboard.dto;

import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.entity.UserStatus;

import java.time.Instant;

/**
 * DTO tóm tắt thông tin khách hàng mới đăng ký gần nhất cho bảng Top 5 trên Dashboard.
 *
 * @param userId    ID khách hàng
 * @param fullName  họ tên khách hàng
 * @param createdAt thời điểm đăng ký tài khoản
 * @param status    trạng thái tài khoản (ACTIVE / LOCKED)
 */
public record RecentCustomerResponse(
        Long userId,
        String fullName,
        Instant createdAt,
        UserStatus status
) {
    /**
     * Chuyển đổi từ thực thể {@link User} sang {@link RecentCustomerResponse}.
     *
     * @param user thực thể người dùng
     * @return {@link RecentCustomerResponse}
     */
    public static RecentCustomerResponse fromEntity(User user) {
        return new RecentCustomerResponse(
                user.getId(),
                user.getFullName(),
                user.getCreatedAt(),
                user.getStatus()
        );
    }
}
