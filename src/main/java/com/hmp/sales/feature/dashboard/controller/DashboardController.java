package com.hmp.sales.feature.dashboard.controller;

import com.hmp.sales.common.response.ApiSuccessResponse;
import com.hmp.sales.feature.dashboard.dto.DashboardOverviewResponse;
import com.hmp.sales.feature.dashboard.service.DashboardService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller cung cấp dữ liệu thống kê tổng quan Dashboard cho Admin và Quản lý.
 */
@RestController
@RequestMapping("/api/v1")
public class DashboardController {

    private final DashboardService dashboardService;

    /**
     * Khởi tạo DashboardController với {@link DashboardService}.
     *
     * @param dashboardService interface dịch vụ thống kê tổng quan
     */
    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    /**
     * Lấy số liệu thống kê tổng quan dành cho Quản trị viên (Admin).
     *
     * @return {@link DashboardOverviewResponse} bọc trong {@link ApiSuccessResponse}
     */
    @GetMapping("/admin/dashboard/overview")
    public ResponseEntity<ApiSuccessResponse<DashboardOverviewResponse>> getAdminOverview() {
        DashboardOverviewResponse overview = dashboardService.getAdminOverview();
        return ResponseEntity.ok(ApiSuccessResponse.success("Lấy thống kê tổng quan Admin thành công.", overview));
    }

    /**
     * Lấy số liệu thống kê tổng quan dành cho Quản lý (Manager).
     *
     * @return {@link DashboardOverviewResponse} bọc trong {@link ApiSuccessResponse}
     */
    @GetMapping("/manager/dashboard/overview")
    public ResponseEntity<ApiSuccessResponse<DashboardOverviewResponse>> getManagerOverview() {
        DashboardOverviewResponse overview = dashboardService.getManagerOverview();
        return ResponseEntity.ok(ApiSuccessResponse.success("Lấy thống kê tổng quan Quản lý thành công.", overview));
    }
}
