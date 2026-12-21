package com.hmp.sales.feature.dashboard.dto;

/**
 * DTO thống kê số lượng đơn hàng trong ngày hôm nay theo từng trạng thái.
 *
 * @param total      tổng số đơn hàng hôm nay
 * @param pending    số đơn chờ xác nhận
 * @param confirmed  số đơn đã xác nhận
 * @param processing số đơn đang xử lý
 * @param shipping   số đơn đang giao
 * @param completed  số đơn hoàn thành
 * @param cancelled  số đơn đã hủy
 */
public record TodayOrderStatusSummaryResponse(
        long total,
        long pending,
        long confirmed,
        long processing,
        long shipping,
        long completed,
        long cancelled
) {
}
