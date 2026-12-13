package com.hmp.sales.feature.debt.controller;

import com.hmp.sales.common.exception.GlobalExceptionHandler;
import com.hmp.sales.common.exception.UnauthorizedOperationException;
import com.hmp.sales.common.response.PageResponse;
import com.hmp.sales.config.AppProperties;
import com.hmp.sales.feature.debt.dto.DebtDetailResponse;
import com.hmp.sales.feature.debt.dto.DebtSummaryResponse;
import com.hmp.sales.feature.debt.service.DebtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
@DisplayName("CustomerDebtController Tests")
class CustomerDebtControllerTest {

    private MockMvc mockMvc;

    @Mock
    private DebtService debtService;

    @Mock
    private AppProperties appProperties;

    @InjectMocks
    private CustomerDebtController customerDebtController;

    private TestingAuthenticationToken authentication;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(customerDebtController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        authentication = new TestingAuthenticationToken("10", null);
    }

    @Test
    @DisplayName("GET /api/v1/debts - Khách hàng xem danh sách công nợ của mình trả về 200")
    void getMyDebts_success_returns200() throws Exception {
        DebtSummaryResponse summary = new DebtSummaryResponse(
                1L, 10025L, 10L, "Nguyễn Văn Khách", "0987654321",
                5_000_000L, 1_000_000L, 4_000_000L, false, Instant.now(), null);
        PageResponse<DebtSummaryResponse> page = PageResponse.from(new PageImpl<>(List.of(summary), PageRequest.of(0, 20), 1));

        when(debtService.getMyDebts(eq(10L), any(), any(), any(), any(), any())).thenReturn(page);

        mockMvc.perform(get("/api/v1/debts").principal(authentication))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result[0].debtId").value(1));
    }

    @Test
    @DisplayName("GET /api/v1/debts/order/{orderId} - Khách hàng xem công nợ theo đơn hàng của mình trả về 200")
    void getMyDebtByOrderId_success_returns200() throws Exception {
        DebtDetailResponse detail = new DebtDetailResponse(
                1L, 10025L, 10L, "Nguyễn Văn Khách", "0987654321",
                5_000_000L, 1_000_000L, 4_000_000L, false, Instant.now(), Instant.now(), null, List.of());
        when(debtService.getMyDebtByOrderId(10L, 10025L)).thenReturn(detail);

        mockMvc.perform(get("/api/v1/debts/order/10025").principal(authentication))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderId").value(10025))
                .andExpect(jsonPath("$.data.remainingAmount").value(4000000));
    }

    @Test
    @DisplayName("GET /api/v1/debts/order/{orderId} - Xem công nợ theo đơn hàng của người khác trả về 403")
    void getMyDebtByOrderId_forbidden_returns403() throws Exception {
        when(debtService.getMyDebtByOrderId(10L, 99999L))
                .thenThrow(new UnauthorizedOperationException("Bạn không có quyền xem thông tin công nợ của đơn hàng này."));

        mockMvc.perform(get("/api/v1/debts/order/99999").principal(authentication))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /api/v1/debts/{debtId} - Khách hàng xem chi tiết công nợ của mình trả về 200")
    void getMyDebtDetail_success_returns200() throws Exception {
        DebtDetailResponse detail = new DebtDetailResponse(
                1L, 10025L, 10L, "Nguyễn Văn Khách", "0987654321",
                5_000_000L, 1_000_000L, 4_000_000L, false, Instant.now(), Instant.now(), null, List.of());
        when(debtService.getMyDebtDetail(10L, 1L)).thenReturn(detail);

        mockMvc.perform(get("/api/v1/debts/1").principal(authentication))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.remainingAmount").value(4000000));
    }

    @Test
    @DisplayName("GET /api/v1/debts/{debtId} - Xem công nợ người khác trả về 403")
    void getMyDebtDetail_forbidden_returns403() throws Exception {
        when(debtService.getMyDebtDetail(10L, 99L))
                .thenThrow(new UnauthorizedOperationException("Bạn không có quyền xem thông tin công nợ này."));

        mockMvc.perform(get("/api/v1/debts/99").principal(authentication))
                .andExpect(status().isForbidden());
    }
}
