package com.hmp.sales.feature.systemlog.controller;

import com.hmp.sales.common.exception.GlobalExceptionHandler;
import com.hmp.sales.feature.systemlog.dto.SystemLogDetailResponse;
import com.hmp.sales.feature.systemlog.dto.SystemLogSearchRequest;
import com.hmp.sales.feature.systemlog.dto.SystemLogSummaryResponse;
import com.hmp.sales.feature.systemlog.service.SystemLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
@DisplayName("AdminSystemLogController Unit Tests")
class AdminSystemLogControllerTest {

    private MockMvc mockMvc;

    @Mock
    private SystemLogService systemLogService;

    @InjectMocks
    private AdminSystemLogController adminSystemLogController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(adminSystemLogController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/v1/admin/system-logs - Danh sách nhật ký đầy đủ các trường Summary")
    void searchLogs_success() throws Exception {
        SystemLogSummaryResponse item = new SystemLogSummaryResponse(
                9001L,
                2001L,
                "Trần Văn B",
                "manager@hmp.vn",
                "ROLE_MANAGER",
                "PRODUCT_UPDATE",
                "PRODUCT",
                100L,
                "#SP100",
                "Updated product 100",
                "Chrome 131 trên Windows 10",
                "127.0.0.1",
                "SUCCESS",
                Instant.parse("2026-10-01T09:40:00Z")
        );
        var page = new PageImpl<>(List.of(item));
        when(systemLogService.search(any(SystemLogSearchRequest.class), anyInt(), anyInt()))
                .thenReturn(page);

        mockMvc.perform(get("/api/v1/admin/system-logs")
                        .param("activity", "PRODUCT_UPDATE")
                        .param("actionGroup", "UPDATE")
                        .param("entityType", "PRODUCT")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.result[0].logId").value(9001))
                .andExpect(jsonPath("$.data.result[0].actorName").value("Trần Văn B"))
                .andExpect(jsonPath("$.data.result[0].actorEmail").value("manager@hmp.vn"))
                .andExpect(jsonPath("$.data.result[0].entityCode").value("#SP100"))
                .andExpect(jsonPath("$.data.result[0].deviceInfo").value("Chrome 131 trên Windows 10"))
                .andExpect(jsonPath("$.data.result[0].ipAddress").value("127.0.0.1"))
                .andExpect(jsonPath("$.data.result[0].status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.meta.page").value(0))
                .andExpect(jsonPath("$.data.meta.totalElements").value(1));
    }

    @Test
    @DisplayName("GET /api/v1/admin/system-logs/{logId} - Trả về chi tiết bản ghi đầy đủ")
    void getLog_success() throws Exception {
        SystemLogDetailResponse detail = new SystemLogDetailResponse(
                9001L,
                2001L,
                "Trần Văn B",
                "manager@hmp.vn",
                "ROLE_MANAGER",
                "PRODUCT_UPDATE",
                "PRODUCT",
                100L,
                "#SP100",
                "Updated product 100",
                "{\"name\":\"Old\"}",
                "{\"name\":\"New\"}",
                "192.168.1.10",
                "Chrome 131 trên Windows 10",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0.0.0",
                "PUT",
                "/api/v1/manager/products/100",
                "SUCCESS",
                null,
                Instant.parse("2026-10-01T09:40:00Z")
        );
        when(systemLogService.getById(eq(9001L))).thenReturn(detail);

        mockMvc.perform(get("/api/v1/admin/system-logs/9001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.logId").value(9001))
                .andExpect(jsonPath("$.data.actorName").value("Trần Văn B"))
                .andExpect(jsonPath("$.data.actorRole").value("ROLE_MANAGER"))
                .andExpect(jsonPath("$.data.entityType").value("PRODUCT"))
                .andExpect(jsonPath("$.data.entityCode").value("#SP100"))
                .andExpect(jsonPath("$.data.httpMethod").value("PUT"))
                .andExpect(jsonPath("$.data.endpoint").value("/api/v1/manager/products/100"))
                .andExpect(jsonPath("$.data.deviceInfo").value("Chrome 131 trên Windows 10"))
                .andExpect(jsonPath("$.data.ipAddress").value("192.168.1.10"));
    }
}
