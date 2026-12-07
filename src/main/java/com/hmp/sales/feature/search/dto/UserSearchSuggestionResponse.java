package com.hmp.sales.feature.search.dto;

import com.hmp.sales.feature.user.entity.UserStatus;

/**
 * DTO phản hồi gợi ý tìm kiếm người dùng dành cho Admin.
 * <p>
 * Chỉ phục vụ endpoint quản trị đã được xác thực và phân quyền; không sử dụng
 * cho endpoint tìm kiếm công khai.
 *
 * @param userId   ID định danh người dùng
 * @param fullName họ và tên đầy đủ
 * @param email    địa chỉ email
 * @param phone    số điện thoại (có thể null)
 * @param role     mã vai trò (ADMIN, MANAGER, CUSTOMER)
 * @param status   trạng thái tài khoản (ACTIVE, LOCKED)
 */
public record UserSearchSuggestionResponse(
        Long userId,
        String fullName,
        String email,
        String phone,
        String role,
        UserStatus status
) {
    /**
     * Chuyển đổi từ {@link UserSuggestionIndexItem} trong RAM sang DTO phản hồi.
     *
     * @param item bản ghi chỉ mục người dùng trong RAM
     * @return DTO phản hồi gợi ý người dùng
     */
    public static UserSearchSuggestionResponse fromIndexItem(UserSuggestionIndexItem item) {
        return new UserSearchSuggestionResponse(
                item.userId(),
                item.fullName(),
                item.email(),
                item.phone(),
                item.role(),
                item.status()
        );
    }
}
