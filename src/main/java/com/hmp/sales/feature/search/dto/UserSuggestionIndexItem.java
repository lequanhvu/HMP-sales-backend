package com.hmp.sales.feature.search.dto;

import com.hmp.sales.feature.user.entity.UserStatus;

/**
 * Bản ghi chỉ mục gợi ý người dùng siêu nhẹ lưu trữ trong bộ nhớ RAM.
 * <p>
 * Không giữ tham chiếu đến JPA Entity {@code User} để tránh rò rỉ bộ nhớ.
 *
 * @param userId           ID người dùng
 * @param fullName         họ tên đầy đủ có dấu
 * @param unaccentFullName họ tên chuẩn hóa chữ thường không dấu
 * @param email            địa chỉ email gốc
 * @param emailLower       địa chỉ email chữ thường phục vụ đối chiếu
 * @param phone            số điện thoại (có thể null)
 * @param role             mã vai trò (ADMIN, MANAGER, CUSTOMER)
 * @param status           trạng thái tài khoản (ACTIVE, LOCKED)
 */
public record UserSuggestionIndexItem(
        Long userId,
        String fullName,
        String unaccentFullName,
        String email,
        String emailLower,
        String phone,
        String role,
        UserStatus status
) {
}
