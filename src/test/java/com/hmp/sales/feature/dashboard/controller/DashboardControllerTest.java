package com.hmp.sales.feature.dashboard.controller;

import com.hmp.sales.feature.dashboard.dto.DashboardOverviewResponse;
import com.hmp.sales.feature.dashboard.dto.MonthlyOrderCountResponse;
import com.hmp.sales.feature.dashboard.dto.RecentCustomerResponse;
import com.hmp.sales.feature.dashboard.dto.TodayOrderStatusSummaryResponse;
import com.hmp.sales.feature.dashboard.service.DashboardService;
import com.hmp.sales.feature.user.entity.UserStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Controller test cho {@link DashboardController}.
 */
@ExtendWith(MockitoExtension.class)
class DashboardControllerTest {

    private MockMvc mockMvc;

    @Mock
    private DashboardService dashboardService;

    @InjectMocks
    private DashboardController dashboardController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(dashboardController).build();
    }

    @Test
    @DisplayName("getAdminOverview_returns200WithMetrics")
    void getAdminOverview_returns200WithMetrics() throws Exception {
        DashboardOverviewResponse response = new DashboardOverviewResponse(
                12L, 30L, 45L, 6L, 2026,
                List.of(new MonthlyOrderCountResponse(1, 5L)),
                new TodayOrderStatusSummaryResponse(3L, 1L, 0L, 1L, 0L, 1L, 0L),
                List.of(new RecentCustomerResponse(10L, "Trần Thị B", Instant.now(), UserStatus.ACTIVE))
        );
        when(dashboardService.getAdminOverview()).thenReturn(response);

        mockMvc.perform(get("/api/v1/admin/dashboard/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.activeProductsCount").value(12))
                .andExpect(jsonPath("$.data.currentMonthOrdersCount").value(30))
                .andExpect(jsonPath("$.data.activeUsersCount").value(45))
                .andExpect(jsonPath("$.data.currentYearUncompletedDebtsCount").value(6))
                .andExpect(jsonPath("$.data.todayOrders.total").value(3))
                .andExpect(jsonPath("$.data.recentCustomers[0].fullName").value("Trần Thị B"));
    }

    @Test
    @DisplayName("getManagerOverview_returns200WithMetrics")
    void getManagerOverview_returns200WithMetrics() throws Exception {
        DashboardOverviewResponse response = new DashboardOverviewResponse(
                12L, 30L, 38L, 6L, 2026,
                List.of(new MonthlyOrderCountResponse(1, 5L)),
                new TodayOrderStatusSummaryResponse(2L, 2L, 0L, 0L, 0L, 0L, 0L)
        );
        when(dashboardService.getManagerOverview()).thenReturn(response);

        mockMvc.perform(get("/api/v1/manager/dashboard/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.activeUsersCount").value(38))
                .andExpect(jsonPath("$.data.todayOrders.pending").value(2));
    }
}
