package com.hmp.sales.feature.dashboard.service;

import com.hmp.sales.feature.dashboard.dto.DashboardOverviewResponse;
import com.hmp.sales.feature.dashboard.service.impl.DashboardServiceImpl;
import com.hmp.sales.feature.debt.repository.CustomerDebtRepository;
import com.hmp.sales.feature.order.entity.OrderStatus;
import com.hmp.sales.feature.order.repository.OrderRepository;
import com.hmp.sales.feature.product.entity.ProductStatus;
import com.hmp.sales.feature.product.repository.ProductRepository;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.entity.UserStatus;
import com.hmp.sales.feature.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link DashboardServiceImpl}.
 */
@ExtendWith(MockitoExtension.class)
class DashboardServiceImplTest {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Mock
    private ProductRepository productRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private CustomerDebtRepository customerDebtRepository;

    @InjectMocks
    private DashboardServiceImpl dashboardService;

    @Test
    @DisplayName("getAdminOverview_validData_returnsAllMetricsAnd12Months")
    void getAdminOverview_validData_returnsAllMetricsAnd12Months() {
        int currentYear = LocalDate.now(VN_ZONE).getYear();
        Instant janDate = LocalDate.of(currentYear, 1, 15).atStartOfDay(VN_ZONE).toInstant();
        Instant marDate1 = LocalDate.of(currentYear, 3, 5).atStartOfDay(VN_ZONE).toInstant();
        Instant marDate2 = LocalDate.of(currentYear, 3, 20).atStartOfDay(VN_ZONE).toInstant();

        when(userRepository.countByStatusAndIsDeletedFalse(UserStatus.ACTIVE)).thenReturn(42L);
        when(productRepository.countByStatusAndIsDeletedFalse(ProductStatus.ACTIVE)).thenReturn(18L);
        when(orderRepository.countByIsDeletedFalseAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(any(), any()))
                .thenReturn(15L);
        when(customerDebtRepository
                .countByIsCompletedFalseAndIsDeletedFalseAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(any(), any()))
                .thenReturn(7L);
        when(orderRepository.findCreatedAtBetween(any(), any()))
                .thenReturn(List.of(janDate, marDate1, marDate2));
        when(orderRepository.countByStatusBetween(any(), any()))
                .thenReturn(List.of(
                        new Object[]{OrderStatus.PENDING, 2L},
                        new Object[]{OrderStatus.COMPLETED, 3L}
                ));
        User recentUser = User.builder()
                .id(101L)
                .fullName("Nguyễn Văn A")
                .status(UserStatus.ACTIVE)
                .createdAt(janDate)
                .build();
        when(userRepository.findTop5ByRoleRoleCodeAndIsDeletedFalseOrderByCreatedAtDesc(RoleCode.CUSTOMER))
                .thenReturn(List.of(recentUser));

        DashboardOverviewResponse result = dashboardService.getAdminOverview();

        assertThat(result.activeProductsCount()).isEqualTo(18L);
        assertThat(result.currentMonthOrdersCount()).isEqualTo(15L);
        assertThat(result.activeUsersCount()).isEqualTo(42L);
        assertThat(result.currentYearUncompletedDebtsCount()).isEqualTo(7L);
        assertThat(result.currentYear()).isEqualTo(currentYear);
        assertThat(result.monthlyOrders()).hasSize(12);
        assertThat(result.monthlyOrders().get(0).month()).isEqualTo(1);
        assertThat(result.monthlyOrders().get(0).orderCount()).isEqualTo(1L);
        assertThat(result.monthlyOrders().get(2).month()).isEqualTo(3);
        assertThat(result.monthlyOrders().get(2).orderCount()).isEqualTo(2L);
        assertThat(result.todayOrders().total()).isEqualTo(5L);
        assertThat(result.todayOrders().pending()).isEqualTo(2L);
        assertThat(result.todayOrders().completed()).isEqualTo(3L);
        assertThat(result.todayOrders().cancelled()).isZero();
        assertThat(result.recentCustomers()).hasSize(1);
        assertThat(result.recentCustomers().get(0).fullName()).isEqualTo("Nguyễn Văn A");
    }

    @Test
    @DisplayName("getManagerOverview_scopesUsersToCustomerAndManagerOnly")
    void getManagerOverview_scopesUsersToCustomerAndManagerOnly() {
        when(userRepository.countByStatusAndRoleRoleCodeInAndIsDeletedFalse(
                eq(UserStatus.ACTIVE), eq(List.of(RoleCode.CUSTOMER, RoleCode.MANAGER))))
                .thenReturn(25L);
        when(productRepository.countByStatusAndIsDeletedFalse(ProductStatus.ACTIVE)).thenReturn(10L);
        when(orderRepository.countByIsDeletedFalseAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(any(), any()))
                .thenReturn(4L);
        when(customerDebtRepository
                .countByIsCompletedFalseAndIsDeletedFalseAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(any(), any()))
                .thenReturn(2L);
        when(orderRepository.findCreatedAtBetween(any(), any())).thenReturn(List.of());
        when(orderRepository.countByStatusBetween(any(), any())).thenReturn(List.of());

        DashboardOverviewResponse result = dashboardService.getManagerOverview();

        assertThat(result.activeUsersCount()).isEqualTo(25L);
        assertThat(result.activeProductsCount()).isEqualTo(10L);
        assertThat(result.currentMonthOrdersCount()).isEqualTo(4L);
        assertThat(result.currentYearUncompletedDebtsCount()).isEqualTo(2L);
        assertThat(result.monthlyOrders()).hasSize(12);
        assertThat(result.todayOrders().total()).isZero();
    }
}
