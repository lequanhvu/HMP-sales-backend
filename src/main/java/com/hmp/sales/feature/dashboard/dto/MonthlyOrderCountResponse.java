package com.hmp.sales.feature.dashboard.dto;

/**
 * DTO biểu diễn số lượng đơn hàng theo từng tháng trong năm hiện tại.
 *
 * @param month      tháng trong năm (1..12)
 * @param orderCount tổng số đơn hàng tạo trong tháng (chưa xóa mềm)
 */
public record MonthlyOrderCountResponse(
        int month,
        long orderCount
) {
}
