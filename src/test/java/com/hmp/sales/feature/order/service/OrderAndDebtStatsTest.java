package com.hmp.sales.feature.order.service;

import com.hmp.sales.config.AppProperties;
import com.hmp.sales.feature.debt.controller.CustomerDebtController;
import com.hmp.sales.feature.debt.controller.ManagerDebtController;
import com.hmp.sales.feature.debt.dto.DebtStatsResponse;
import com.hmp.sales.feature.debt.repository.CustomerDebtRepository;
import com.hmp.sales.feature.debt.repository.DebtPaymentRepository;
import com.hmp.sales.feature.debt.service.DebtService;
import com.hmp.sales.feature.debt.service.impl.DebtServiceImpl;
import com.hmp.sales.feature.order.controller.ManagerOrderController;
import com.hmp.sales.feature.order.dto.ManagerOrderFilterRequest;
import com.hmp.sales.feature.order.dto.ManagerOrderStatsResponse;
import com.hmp.sales.feature.order.repository.OrderItemRepository;
import com.hmp.sales.feature.order.repository.OrderRepository;
import com.hmp.sales.feature.order.repository.OrderStatusHistoryRepository;
import com.hmp.sales.feature.order.service.impl.ManagerOrderServiceImpl;
import com.hmp.sales.feature.product.repository.ProductPriceRepository;
import com.hmp.sales.feature.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Unit & Controller tests cho API thống kê công nợ và đơn hàng theo bộ lọc.
 */
@ExtendWith(MockitoExtension.class)
class OrderAndDebtStatsTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderItemRepository orderItemRepository;
    @Mock
    private OrderStatusHistoryRepository orderStatusHistoryRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ProductPriceRepository productPriceRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private CustomerDebtRepository customerDebtRepository;
    @Mock
    private DebtPaymentRepository debtPaymentRepository;

    @Test
    @DisplayName("getOrderStats_delegatesSpecificationToRepository")
    @SuppressWarnings("unchecked")
    void getOrderStats_delegatesSpecificationToRepository() {
        ManagerOrderServiceImpl service = new ManagerOrderServiceImpl(
                orderRepository, orderItemRepository, orderStatusHistoryRepository,
                userRepository, productPriceRepository, eventPublisher);
        ManagerOrderStatsResponse expected = new ManagerOrderStatsResponse(10L, 3L, 5L, 125_000_000L);
        when(orderRepository.computeManagerOrderStats(any(Specification.class))).thenReturn(expected);

        ManagerOrderStatsResponse actual = service.getOrderStats(
                new ManagerOrderFilterRequest(null, null, "Nguyen", null, null, null, null));

        assertThat(actual.totalOrders()).isEqualTo(10L);
        assertThat(actual.pendingOrders()).isEqualTo(3L);
        assertThat(actual.completedOrders()).isEqualTo(5L);
        assertThat(actual.totalAmount()).isEqualTo(125_000_000L);
    }

    @Test
    @DisplayName("getManagerAndMyDebtStats_delegatesSpecificationToRepository")
    @SuppressWarnings("unchecked")
    void getManagerAndMyDebtStats_delegatesSpecificationToRepository() {
        DebtServiceImpl debtService = new DebtServiceImpl(
                customerDebtRepository, debtPaymentRepository, orderRepository, userRepository, eventPublisher, null);
        DebtStatsResponse expected = new DebtStatsResponse(8L, 5L, 3L, 45_000_000L);
        when(customerDebtRepository.computeStats(any(Specification.class))).thenReturn(expected);

        DebtStatsResponse managerStats = debtService.getManagerDebtStats("090", null, false, null, null);
        DebtStatsResponse customerStats = debtService.getMyDebtStats(99L, null, false, null, null);

        assertThat(managerStats.totalRemainingAmount()).isEqualTo(45_000_000L);
        assertThat(customerStats.pendingDebts()).isEqualTo(5L);
    }

    @Test
    @DisplayName("statsEndpoints_return200WithStatsPayload")
    void statsEndpoints_return200WithStatsPayload() throws Exception {
        ManagerOrderService managerOrderService = mock(ManagerOrderService.class);
        DebtService debtService = mock(DebtService.class);
        AppProperties appProperties = mock(AppProperties.class);

        when(managerOrderService.getOrderStats(any()))
                .thenReturn(new ManagerOrderStatsResponse(12L, 2L, 7L, 80_000_000L));
        when(debtService.getManagerDebtStats(any(), any(), any(), any(), any()))
                .thenReturn(new DebtStatsResponse(6L, 4L, 2L, 19_500_000L));
        when(debtService.getMyDebtStats(any(), any(), any(), any(), any()))
                .thenReturn(new DebtStatsResponse(3L, 2L, 1L, 8_000_000L));

        MockMvc orderMvc = MockMvcBuilders.standaloneSetup(
                new ManagerOrderController(managerOrderService, appProperties)).build();
        MockMvc managerDebtMvc = MockMvcBuilders.standaloneSetup(
                new ManagerDebtController(debtService, appProperties)).build();
        MockMvc customerDebtMvc = MockMvcBuilders.standaloneSetup(
                new CustomerDebtController(debtService, appProperties)).build();

        orderMvc.perform(get("/api/v1/manager/orders/stats").param("customerName", "An"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalOrders").value(12))
                .andExpect(jsonPath("$.data.completedOrders").value(7))
                .andExpect(jsonPath("$.data.totalAmount").value(80_000_000));

        managerDebtMvc.perform(get("/api/v1/manager/debts/stats").param("isCompleted", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalDebts").value(6))
                .andExpect(jsonPath("$.data.totalRemainingAmount").value(19_500_000));

        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("99")
                .build();
        customerDebtMvc.perform(get("/api/v1/debts/stats")
                        .principal(new TestingAuthenticationToken(jwt, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pendingDebts").value(2))
                .andExpect(jsonPath("$.data.totalRemainingAmount").value(8_000_000));
    }
}
