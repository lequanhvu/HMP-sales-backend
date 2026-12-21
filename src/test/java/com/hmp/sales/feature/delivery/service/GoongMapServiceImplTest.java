package com.hmp.sales.feature.delivery.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.config.AppProperties;
import com.hmp.sales.feature.delivery.dto.GoongLocationResponse;
import com.hmp.sales.feature.delivery.dto.GoongPlaceSuggestionResponse;
import com.hmp.sales.feature.delivery.dto.StoreInfoResponse;
import com.hmp.sales.feature.delivery.service.impl.GoongMapServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests cho {@link GoongMapServiceImpl}.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("GoongMapServiceImpl Unit Tests")
class GoongMapServiceImplTest {

    @Mock
    private DeliveryService deliveryService;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private RestClient restClient;

    @Mock
    private RestClient.RequestHeadersUriSpec<?> requestHeadersUriSpec;

    @Mock
    private RestClient.RequestHeadersSpec<?> requestHeadersSpec;

    @Mock
    private RestClient.ResponseSpec responseSpec;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(anyString())).thenReturn(1L);

        doReturn(requestHeadersUriSpec).when(restClient).get();
        doReturn(requestHeadersSpec).when(requestHeadersUriSpec).uri(any(URI.class));
        when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);

        when(deliveryService.getStoreInfo()).thenReturn(new StoreInfoResponse(
                "Xưởng HMP",
                "Huyện Thái Thụy, Thái Bình",
                new BigDecimal("20.539160"),
                new BigDecimal("106.516880"),
                new BigDecimal("25.0"),
                "0987654321",
                "test-maptiles-key"
        ));
    }

    private GoongMapServiceImpl createService(boolean enabled, String apiKey, int rateLimitPerMinute) {
        AppProperties.GoongProperties goongProps = new AppProperties.GoongProperties(
                enabled, "test-maptiles-key", apiKey, "https://rsapi.goong.io", 24, rateLimitPerMinute);
        AppProperties appProps = new AppProperties(null, null, null, null, null, null, null, null, null, goongProps);
        return new GoongMapServiceImpl(appProps, deliveryService, stringRedisTemplate, objectMapper, restClient);
    }

    @Test
    @DisplayName("autocompletePlaces: Gắn tọa độ tâm đại lý & sessiontoken, phân tích danh sách gợi ý chuẩn xác")
    void autocompletePlaces_withStoreLocationBias_returnsSuggestions() {
        GoongMapServiceImpl service = createService(true, "secret-goong-api-key", 30);
        String mockJson = """
                {
                  "status": "OK",
                  "predictions": [
                    {
                      "place_id": "place_cho_thai_giang",
                      "description": "Chợ Thái Giang, Xã Thái Giang, Thái Thụy, Thái Bình",
                      "structured_formatting": {
                        "main_text": "Chợ Thái Giang",
                        "secondary_text": "Xã Thái Giang, Thái Thụy, Thái Bình"
                      }
                    }
                  ]
                }
                """;
        when(responseSpec.body(String.class)).thenReturn(mockJson);

        List<GoongPlaceSuggestionResponse> result = service.autocompletePlaces("Chợ Thái Giang", "sess-123", "127.0.0.1");

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().placeId()).isEqualTo("place_cho_thai_giang");
        assertThat(result.getFirst().mainText()).isEqualTo("Chợ Thái Giang");

        ArgumentCaptor<URI> uriCaptor = ArgumentCaptor.forClass(URI.class);
        verify(requestHeadersUriSpec).uri(uriCaptor.capture());
        String calledUri = uriCaptor.getValue().toString();
        assertThat(calledUri).contains("location=20.539160,106.516880");
        assertThat(calledUri).contains("sessiontoken=sess-123");
    }

    @Test
    @DisplayName("getPlaceDetail: Trả về từ Redis cache mà không tốn request gọi sang Goong")
    void getPlaceDetail_cacheHit_skipsOutboundRequest() throws Exception {
        GoongMapServiceImpl service = createService(true, "secret-goong-api-key", 30);
        GoongLocationResponse cachedLoc = new GoongLocationResponse(
                "place_1", "UBND Xã Thái Giang", 20.5401, 106.5202, "NONE", null);
        when(valueOperations.get(anyString())).thenReturn(objectMapper.writeValueAsString(cachedLoc));

        Optional<GoongLocationResponse> res = service.getPlaceDetail("place_1", "sess-123", "127.0.0.1");

        assertThat(res).isPresent();
        assertThat(res.get().address()).isEqualTo("UBND Xã Thái Giang");
        verify(restClient, never()).get();
    }

    @Test
    @DisplayName("getPlaceDetail: Cache miss gọi Goong Place Detail và lưu lại vào Redis 24h")
    void getPlaceDetail_cacheMiss_fetchesAndCachesResult() {
        GoongMapServiceImpl service = createService(true, "secret-goong-api-key", 30);
        when(valueOperations.get(anyString())).thenReturn(null);
        String detailJson = """
                {
                  "status": "OK",
                  "result": {
                    "place_id": "place_1",
                    "formatted_address": "Trạm Y Tế Xã Thái Giang, Thái Thụy, Thái Bình",
                    "geometry": { "location": { "lat": 20.5412, "lng": 106.5189 } }
                  }
                }
                """;
        when(responseSpec.body(String.class)).thenReturn(detailJson);

        Optional<GoongLocationResponse> res = service.getPlaceDetail("place_1", "sess-123", "127.0.0.1");

        assertThat(res).isPresent();
        assertThat(res.get().lat()).isEqualTo(20.5412);
        assertThat(res.get().isFallback()).isFalse();
        verify(valueOperations).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    @DisplayName("geocodeWithFallback: Thôn/xóm quá sâu không có dữ liệu -> tự động Fallback về tâm Xã (WARD)")
    void geocodeWithFallback_deepVillageNotFound_fallsBackToWardCenter() {
        GoongMapServiceImpl service = createService(true, "secret-goong-api-key", 30);
        when(valueOperations.get(anyString())).thenReturn(null);

        String zeroResultsJson = """
                { "status": "ZERO_RESULTS", "results": [] }
                """;
        String wardCenterJson = """
                {
                  "status": "OK",
                  "results": [
                    {
                      "place_id": "ward_thai_giang",
                      "formatted_address": "Xã Thái Giang, Huyện Thái Thụy, Tỉnh Thái Bình",
                      "geometry": { "location": { "lat": 20.5385, "lng": 106.5155 } }
                    }
                  ]
                }
                """;
        when(responseSpec.body(String.class)).thenReturn(zeroResultsJson, zeroResultsJson, wardCenterJson);

        Optional<GoongLocationResponse> res = service.geocodeWithFallback(
                "Nhà ông Ba cạnh trạm bơm đội 9",
                "Xã Thái Giang",
                "Huyện Thái Thụy",
                "Tỉnh Thái Bình",
                "127.0.0.1"
        );

        assertThat(res).isPresent();
        assertThat(res.get().fallbackLevel()).isEqualTo("WARD");
        assertThat(res.get().isFallback()).isTrue();
        assertThat(res.get().landmarkHint()).isEqualTo("Nhà ông Ba cạnh trạm bơm đội 9");
        assertThat(res.get().lat()).isEqualTo(20.5385);
        verify(restClient, times(3)).get();
    }

    @Test
    @DisplayName("Rate Limit: Ném BusinessRuleException khi 1 IP vượt quá hạn mức tìm kiếm trong 1 phút")
    void autocompletePlaces_exceedsIpRateLimit_throwsBusinessRuleException() {
        GoongMapServiceImpl service = createService(true, "secret-goong-api-key", 5);
        when(valueOperations.increment(anyString())).thenReturn(6L);

        assertThatThrownBy(() -> service.autocompletePlaces("Chợ Thái Giang", null, "10.0.0.99"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("quá nhanh");
        verify(restClient, never()).get();
    }

    @Test
    @DisplayName("Graceful Degradation: Khi chưa cấu hình API Key hoặc Goong lỗi mạng -> trả về rỗng an toàn")
    void missingApiKeyOrNetworkError_returnsEmptyGracefully() {
        GoongMapServiceImpl unconfigured = createService(true, "", 30);
        assertThat(unconfigured.autocompletePlaces("Chợ Thái Giang", null, "127.0.0.1")).isEmpty();

        GoongMapServiceImpl configured = createService(true, "secret-key", 30);
        when(responseSpec.body(String.class)).thenThrow(new RestClientException("Timeout"));
        assertThat(configured.geocodeWithFallback("Thôn A", "", "", "", "127.0.0.1")).isEmpty();
    }
}
