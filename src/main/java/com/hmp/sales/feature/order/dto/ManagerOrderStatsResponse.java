package com.hmp.sales.feature.order.dto;

/**
 * DTO thống kê tổng hợp đơn hàng theo bộ lọc dành cho Admin & Quản lý.
 *
 * @param totalOrders     tổng số đơn hàng khớp bộ lọc
 * @param pendingOrders   số đơn hàng chờ xác nhận khớp bộ lọc
 * @param completedOrders số đơn hàng đã hoàn thành khớp bộ lọc
 * @param totalAmount     tổng giá trị các đơn hàng khớp bộ lọc (không tính đơn đã hủy, VND)
 */
public record ManagerOrderStatsResponse(
        long totalOrders,
        long pendingOrders,
        long completedOrders,
        long totalAmount
) {
}
