package com.hmp.sales.feature.debt.controller;

import com.hmp.sales.common.exception.GlobalExceptionHandler;
import com.hmp.sales.common.response.PageResponse;
import com.hmp.sales.config.AppProperties;
import com.hmp.sales.feature.debt.dto.DebtDetailResponse;
import com.hmp.sales.feature.debt.dto.DebtPaymentResponse;
import com.hmp.sales.feature.debt.dto.DebtSummaryResponse;
import com.hmp.sales.feature.debt.entity.PaymentMethod;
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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
@DisplayName("ManagerDebtController Tests")
class ManagerDebtControllerTest {

    private MockMvc mockMvc;

    @Mock
    private DebtService debtService;

    @Mock
    private AppProperties appProperties;

    @InjectMocks
    private ManagerDebtController managerDebtController;

    private TestingAuthenticationToken authentication;
    private DebtDetailResponse sampleDetail;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(managerDebtController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        authentication = new TestingAuthenticationToken("2", null);

        sampleDetail = new DebtDetailResponse(
                1L,
                10025L,
                10L,
                "Nguyễn Văn A",
                "0987654321",
                5_000_000L,
                1_000_000L,
                4_000_000L,
                false,
                Instant.now(),
                Instant.now(),
                null,
                List.of(new DebtPaymentResponse(1L, 1L, 1_000_000L, Instant.now(), PaymentMethod.CASH, "Cọc", null))
        );
    }

    @Test
    @DisplayName("POST /api/v1/manager/debts - Tạo công nợ JSON trả về 201")
    void createDebtJson_success_returns201() throws Exception {
        when(debtService.createDebt(eq(2L), any())).thenReturn(sampleDetail);

        mockMvc.perform(post("/api/v1/manager/debts")
                        .principal(authentication)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId": 10025,
                                  "originalAmount": 5000000,
                                  "paidAmount": 1000000,
                                  "paymentMethod": "CASH",
                                  "note": "Cọc"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.debtId").value(1))
                .andExpect(jsonPath("$.data.remainingAmount").value(4000000));
    }

    @Test
    @DisplayName("GET /api/v1/manager/debts - Lấy danh sách công nợ trả về 200")
    void getAllDebts_success_returns200() throws Exception {
        DebtSummaryResponse summary = new DebtSummaryResponse(
                1L, 10025L, 10L, "Nguyễn Văn A", "0987654321",
                5_000_000L, 1_000_000L, 4_000_000L, false, Instant.now(), null);
        PageResponse<DebtSummaryResponse> page = PageResponse.from(new PageImpl<>(List.of(summary), PageRequest.of(0, 20), 1));

        when(debtService.getManagerDebts(any(), any(), any(), any(), any(), any())).thenReturn(page);

        mockMvc.perform(get("/api/v1/manager/debts")
                        .param("updatedFrom", "2026-12-01")
                        .param("updatedTo", "2026-12-31")
                        .principal(authentication))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result[0].orderId").value(10025));
    }

    @Test
    @DisplayName("POST /api/v1/manager/debts/{debtId}/payments - Ghi nhận thanh toán multipart kèm ảnh trả về 201")
    void recordPaymentMultipart_success_returns201() throws Exception {
        when(debtService.recordPayment(eq(2L), eq(1L), any())).thenReturn(sampleDetail);

        MockMultipartFile image = new MockMultipartFile("image", "proof.png", "image/png", new byte[]{1, 2});

        mockMvc.perform(multipart("/api/v1/manager/debts/1/payments")
                        .file(image)
                        .param("amount", "1000000")
                        .param("paymentMethod", "BANK_TRANSFER")
                        .param("note", "Chuyển khoản")
                        .principal(authentication))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.debtId").value(1));
    }

    @Test
    @DisplayName("PATCH /api/v1/manager/debts/{debtId}/payments/{paymentId} - Chỉnh sửa giao dịch thanh toán trả về 200")
    void updatePayment_success_returns200() throws Exception {
        when(debtService.updatePayment(eq(2L), eq(1L), eq(10L), any())).thenReturn(sampleDetail);

        mockMvc.perform(patch("/api/v1/manager/debts/1/payments/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 1500000,
                                  "paymentMethod": "BANK_TRANSFER",
                                  "note": "Điều chỉnh số tiền đã thu"
                                }
                                """)
                        .principal(authentication))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.debtId").value(1));
    }
}
