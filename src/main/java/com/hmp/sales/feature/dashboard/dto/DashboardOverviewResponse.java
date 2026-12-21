package com.hmp.sales.feature.dashboard.dto;

import java.util.List;

/**
 * DTO tổng hợp dữ liệu cho trang Tổng quan (Dashboard) của Admin và Quản lý.
 *
 * @param activeProductsCount              số lượng sản phẩm đang hoạt động
 * @param currentMonthOrdersCount          số lượng đơn hàng trong tháng hiện tại
 * @param activeUsersCount                 số lượng người dùng đang hoạt động
 * @param currentYearUncompletedDebtsCount số lượng công nợ chưa tất toán trong năm hiện tại
 * @param currentYear                      năm hiện tại đang thống kê
 * @param monthlyOrders                    thống kê số lượng đơn hàng 12 tháng trong năm hiện tại
 * @param todayOrders                      thống kê đơn hàng hôm nay theo trạng thái
 * @param recentCustomers                  top 5 khách hàng đăng ký gần nhất
 */
public record DashboardOverviewResponse(
        long activeProductsCount,
        long currentMonthOrdersCount,
        long activeUsersCount,
        long currentYearUncompletedDebtsCount,
        int currentYear,
        List<MonthlyOrderCountResponse> monthlyOrders,
        TodayOrderStatusSummaryResponse todayOrders,
        List<RecentCustomerResponse> recentCustomers
) {
    /**
     * Constructor tương thích ngược khi chưa truyền danh sách khách hàng mới.
     */
    public DashboardOverviewResponse(
            long activeProductsCount,
            long currentMonthOrdersCount,
            long activeUsersCount,
            long currentYearUncompletedDebtsCount,
            int currentYear,
            List<MonthlyOrderCountResponse> monthlyOrders,
            TodayOrderStatusSummaryResponse todayOrders
    ) {
        this(activeProductsCount, currentMonthOrdersCount, activeUsersCount,
                currentYearUncompletedDebtsCount, currentYear, monthlyOrders, todayOrders, List.of());
    }
}
