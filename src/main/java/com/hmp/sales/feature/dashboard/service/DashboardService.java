package com.hmp.sales.feature.dashboard.service;

import com.hmp.sales.feature.dashboard.dto.DashboardOverviewResponse;

/**
 * Interface dịch vụ cung cấp dữ liệu thống kê tổng quan (Dashboard) cho Admin và Quản lý.
 */
public interface DashboardService {

    /**
     * Lấy số liệu thống kê tổng quan hệ thống dành cho Admin.
     *
     * @return {@link DashboardOverviewResponse}
     */
    DashboardOverviewResponse getAdminOverview();

    /**
     * Lấy số liệu thống kê tổng quan hệ thống dành cho Quản lý (giới hạn người dùng CUSTOMER & MANAGER).
     *
     * @return {@link DashboardOverviewResponse}
     */
    DashboardOverviewResponse getManagerOverview();
}
