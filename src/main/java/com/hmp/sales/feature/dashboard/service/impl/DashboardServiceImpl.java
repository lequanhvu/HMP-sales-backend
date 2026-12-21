package com.hmp.sales.feature.dashboard.service.impl;

import com.hmp.sales.feature.dashboard.dto.DashboardOverviewResponse;
import com.hmp.sales.feature.dashboard.dto.MonthlyOrderCountResponse;
import com.hmp.sales.feature.dashboard.dto.RecentCustomerResponse;
import com.hmp.sales.feature.dashboard.dto.TodayOrderStatusSummaryResponse;
import com.hmp.sales.feature.dashboard.service.DashboardService;
import com.hmp.sales.feature.debt.repository.CustomerDebtRepository;
import com.hmp.sales.feature.order.entity.OrderStatus;
import com.hmp.sales.feature.order.repository.OrderRepository;
import com.hmp.sales.feature.product.entity.ProductStatus;
import com.hmp.sales.feature.product.repository.ProductRepository;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.UserStatus;
import com.hmp.sales.feature.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Triển khai dịch vụ thống kê tổng quan Dashboard theo thời gian thực từ PostgreSQL.
 */
@Service
public class DashboardServiceImpl implements DashboardService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final List<RoleCode> MANAGER_VISIBLE_ROLES = List.of(RoleCode.CUSTOMER, RoleCode.MANAGER);

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final CustomerDebtRepository customerDebtRepository;

    /**
     * Khởi tạo DashboardServiceImpl với các repository cần thiết.
     *
     * @param productRepository      repository sản phẩm
     * @param orderRepository        repository đơn hàng
     * @param userRepository         repository người dùng
     * @param customerDebtRepository repository công nợ
     */
    public DashboardServiceImpl(
            ProductRepository productRepository,
            OrderRepository orderRepository,
            UserRepository userRepository,
            CustomerDebtRepository customerDebtRepository
    ) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.customerDebtRepository = customerDebtRepository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public DashboardOverviewResponse getAdminOverview() {
        long activeUsersCount = userRepository.countByStatusAndIsDeletedFalse(UserStatus.ACTIVE);
        return buildOverview(activeUsersCount);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public DashboardOverviewResponse getManagerOverview() {
        long activeUsersCount = userRepository.countByStatusAndRoleRoleCodeInAndIsDeletedFalse(
                UserStatus.ACTIVE, MANAGER_VISIBLE_ROLES);
        return buildOverview(activeUsersCount);
    }

    private DashboardOverviewResponse buildOverview(long activeUsersCount) {
        LocalDate today = LocalDate.now(VN_ZONE);

        Instant todayStart = today.atStartOfDay(VN_ZONE).toInstant();
        Instant tomorrowStart = today.plusDays(1).atStartOfDay(VN_ZONE).toInstant();

        LocalDate firstDayOfMonth = today.withDayOfMonth(1);
        Instant monthStart = firstDayOfMonth.atStartOfDay(VN_ZONE).toInstant();
        Instant nextMonthStart = firstDayOfMonth.plusMonths(1).atStartOfDay(VN_ZONE).toInstant();

        LocalDate firstDayOfYear = today.withDayOfYear(1);
        Instant yearStart = firstDayOfYear.atStartOfDay(VN_ZONE).toInstant();
        Instant nextYearStart = firstDayOfYear.plusYears(1).atStartOfDay(VN_ZONE).toInstant();

        long activeProductsCount = productRepository.countByStatusAndIsDeletedFalse(ProductStatus.ACTIVE);
        long currentMonthOrdersCount = orderRepository.countByIsDeletedFalseAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                monthStart, nextMonthStart);
        long currentYearUncompletedDebtsCount = customerDebtRepository
                .countByIsCompletedFalseAndIsDeletedFalseAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        yearStart, nextYearStart);

        List<MonthlyOrderCountResponse> monthlyOrders = computeMonthlyOrders(yearStart, nextYearStart);
        TodayOrderStatusSummaryResponse todayOrders = computeTodayOrders(todayStart, tomorrowStart);
        List<RecentCustomerResponse> recentCustomers = userRepository
                .findTop5ByRoleRoleCodeAndIsDeletedFalseOrderByCreatedAtDesc(RoleCode.CUSTOMER)
                .stream()
                .map(RecentCustomerResponse::fromEntity)
                .toList();

        return new DashboardOverviewResponse(
                activeProductsCount,
                currentMonthOrdersCount,
                activeUsersCount,
                currentYearUncompletedDebtsCount,
                today.getYear(),
                monthlyOrders,
                todayOrders,
                recentCustomers
        );
    }

    private List<MonthlyOrderCountResponse> computeMonthlyOrders(Instant yearStart, Instant nextYearStart) {
        long[] countsByMonth = new long[13];
        List<Instant> createdDates = orderRepository.findCreatedAtBetween(yearStart, nextYearStart);
        for (Instant createdAt : createdDates) {
            if (createdAt != null) {
                int month = createdAt.atZone(VN_ZONE).getMonthValue();
                countsByMonth[month]++;
            }
        }
        return IntStream.rangeClosed(1, 12)
                .mapToObj(m -> new MonthlyOrderCountResponse(m, countsByMonth[m]))
                .toList();
    }

    private TodayOrderStatusSummaryResponse computeTodayOrders(Instant todayStart, Instant tomorrowStart) {
        Map<OrderStatus, Long> countMap = new EnumMap<>(OrderStatus.class);
        List<Object[]> rows = orderRepository.countByStatusBetween(todayStart, tomorrowStart);
        long total = 0L;
        for (Object[] row : rows) {
            OrderStatus status = (OrderStatus) row[0];
            long count = row[1] instanceof Number num ? num.longValue() : 0L;
            if (status != null) {
                countMap.put(status, count);
                total += count;
            }
        }
        return new TodayOrderStatusSummaryResponse(
                total,
                countMap.getOrDefault(OrderStatus.PENDING, 0L),
                countMap.getOrDefault(OrderStatus.CONFIRMED, 0L),
                countMap.getOrDefault(OrderStatus.PROCESSING, 0L),
                countMap.getOrDefault(OrderStatus.SHIPPING, 0L),
                countMap.getOrDefault(OrderStatus.COMPLETED, 0L),
                countMap.getOrDefault(OrderStatus.CANCELLED, 0L)
        );
    }
}
