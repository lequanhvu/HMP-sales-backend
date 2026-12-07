package com.hmp.sales.feature.user.dto;

import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.UserStatus;
import jakarta.validation.constraints.Size;

/**
 * Request DTO để tìm kiếm và lọc danh sách người dùng.
 * <p>
 * Tất cả các tham số đều là tùy chọn — nếu để trống sẽ trả về toàn bộ danh
 * sách.
 *
 * @param keyword từ khóa tìm kiếm tổng hợp theo họ tên, email hoặc số điện thoại
 * @param role    lọc theo mã vai trò (ADMIN, MANAGER, CUSTOMER)
 * @param status  lọc theo trạng thái tài khoản (ACTIVE, LOCKED)
 * @param page    trang hiện tại (mặc định 0)
 * @param size    kích thước trang (mặc định 20)
 */
public record UserSearchRequest(
        @Size(max = 255, message = "Từ khóa tìm kiếm không được vượt quá 255 ký tự")
        String keyword,

        RoleCode role,

        UserStatus status,

        Integer page,
        Integer size) {
    /** Trang mặc định là 0 nếu không truyền vào. */
    public int pageOrDefault() {
        return page != null && page >= 0 ? page : 0;
    }

    /** Kích thước trang mặc định là 20 nếu không truyền vào. */
    public int sizeOrDefault() {
        return size != null && size > 0 ? size : 20;
    }
}
