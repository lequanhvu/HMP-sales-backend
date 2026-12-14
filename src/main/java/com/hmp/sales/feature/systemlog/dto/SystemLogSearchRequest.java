package com.hmp.sales.feature.systemlog.dto;

import java.time.LocalDate;

/**
 * Bộ lọc tìm kiếm nhật ký hệ thống. Mọi trường đều tùy chọn.
 *
 * @param role        mã vai trò của người thực hiện ({@code ADMIN}, {@code MANAGER}, {@code CUSTOMER})
 * @param activity    mã hành động chính xác (ví dụ {@code PRODUCT_UPDATED})
 * @param fromDate    ngày bắt đầu (tính từ 00:00 UTC)
 * @param toDate      ngày kết thúc (tính đến hết ngày, UTC)
 * @param name        tên người thực hiện, tìm tiếng Việt không dấu
 * @param phone       số điện thoại người thực hiện (khớp một phần)
 * @param email       email người thực hiện (khớp một phần, không phân biệt hoa thường)
 * @param actorId     ID người thực hiện cụ thể
 * @param entityType  loại đối tượng bị tác động ({@code ORDER}, {@code PRODUCT}, {@code USER}...)
 * @param actionGroup nhóm hành động ({@code CREATE}, {@code UPDATE}, {@code DELETE}, {@code AUTH})
 * @param status      trạng thái kết quả ({@code SUCCESS}, {@code FAILED})
 * @param keyword     từ khóa tìm kiếm tổng hợp (mô tả, người thực hiện, mã đối tượng, IP, logId)
 */
public record SystemLogSearchRequest(
        String role,
        String activity,
        LocalDate fromDate,
        LocalDate toDate,
        String name,
        String phone,
        String email,
        Long actorId,
        String entityType,
        String actionGroup,
        String status,
        String keyword
) {
    /**
     * Constructor 7 tham số tương thích ngược cho các unit test cũ.
     */
    public SystemLogSearchRequest(String role, String activity, LocalDate fromDate, LocalDate toDate,
                                  String name, String phone, String email) {
        this(role, activity, fromDate, toDate, name, phone, email, null, null, null, null, null);
    }
}
