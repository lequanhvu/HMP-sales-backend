package com.hmp.sales.feature.delivery.controller;

import com.hmp.sales.common.exception.GlobalExceptionHandler;
import com.hmp.sales.feature.delivery.dto.DeliveryDistanceResponse;
import com.hmp.sales.feature.delivery.dto.GoongLocationResponse;
import com.hmp.sales.feature.delivery.dto.GoongPlaceSuggestionResponse;
import com.hmp.sales.feature.delivery.dto.StoreInfoResponse;
import com.hmp.sales.feature.delivery.service.DeliveryService;
import com.hmp.sales.feature.delivery.service.GoongMapService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
@DisplayName("PublicDeliveryController MockMvc Tests")
class PublicDeliveryControllerTest {

    private MockMvc mockMvc;

    @Mock
    private DeliveryService deliveryService;

    @Mock
    private GoongMapService goongMapService;

    @InjectMocks
    private PublicDeliveryController controller;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/v1/delivery/store-info - Trả về 200 OK kèm thông tin xưởng")
    void getStoreInfo_returns200() throws Exception {
        StoreInfoResponse storeInfo = new StoreInfoResponse(
                "Xưởng Tôn Thép HMP",
                "Huyện Tam Dương, Vĩnh Phúc",
                new BigDecimal("21.352410"),
                new BigDecimal("105.541280"),
                new BigDecimal("25.0"),
                "0987654321"
        );
        when(deliveryService.getStoreInfo()).thenReturn(storeInfo);

        mockMvc.perform(get("/api/v1/delivery/store-info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.storeName").value("Xưởng Tôn Thép HMP"))
                .andExpect(jsonPath("$.data.maxRadiusKm").value(25.0));
    }

    @Test
    @DisplayName("GET /api/v1/delivery/check-distance - Trả về 200 OK với kết quả khoảng cách")
    void checkDistance_returns200() throws Exception {
        BigDecimal lat = new BigDecimal("21.380000");
        BigDecimal lng = new BigDecimal("105.580000");
        DeliveryDistanceResponse distanceResponse = new DeliveryDistanceResponse(
                "Xưởng Tôn Thép HMP",
                "Huyện Tam Dương, Vĩnh Phúc",
                new BigDecimal("21.352410"),
                new BigDecimal("105.541280"),
                new BigDecimal("25.0"),
                new BigDecimal("5.50"),
                true,
                "Nằm trong phạm vi giao hàng"
        );
        when(deliveryService.checkDistance(lat, lng)).thenReturn(distanceResponse);

        mockMvc.perform(get("/api/v1/delivery/check-distance")
                        .param("lat", "21.380000")
                        .param("lng", "21.380000".equals("21.380000") ? "105.580000" : ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.allowed").value(true))
                .andExpect(jsonPath("$.data.distanceKm").value(5.50));
    }

    @Test
    @DisplayName("GET /api/v1/delivery/places/autocomplete - Trả về danh sách gợi ý từ Goong")
    void autocompletePlaces_returns200() throws Exception {
        when(goongMapService.autocompletePlaces(eq("Chợ Thái Giang"), eq("sess-1"), any()))
                .thenReturn(List.of(new GoongPlaceSuggestionResponse(
                        "pid_1", "Chợ Thái Giang, Thái Thụy", "Chợ Thái Giang", "Thái Thụy")));

        mockMvc.perform(get("/api/v1/delivery/places/autocomplete")
                        .param("input", "Chợ Thái Giang")
                        .param("sessionToken", "sess-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data[0].placeId").value("pid_1"));
    }

    @Test
    @DisplayName("GET /api/v1/delivery/geocode - Trả về kết quả định vị có fallback cấp Xã")
    void geocodeAddress_returns200() throws Exception {
        when(goongMapService.geocodeWithFallback(eq("Xóm 4"), eq("Xã Thái Giang"), eq("Huyện Thái Thụy"), eq("Thái Bình"), any()))
                .thenReturn(Optional.of(new GoongLocationResponse(
                        "ward_1", "Xã Thái Giang, Huyện Thái Thụy", 20.5385, 106.5155, "WARD", "Xóm 4")));

        mockMvc.perform(get("/api/v1/delivery/geocode")
                        .param("address", "Xóm 4")
                        .param("ward", "Xã Thái Giang")
                        .param("district", "Huyện Thái Thụy")
                        .param("province", "Thái Bình"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.data.fallbackLevel").value("WARD"))
                .andExpect(jsonPath("$.data.lat").value(20.5385));
    }
}
