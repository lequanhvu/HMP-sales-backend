package com.hmp.sales.feature.delivery.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.util.GeoUtils;
import com.hmp.sales.config.AppProperties;
import com.hmp.sales.feature.delivery.dto.GoongLocationResponse;
import com.hmp.sales.feature.delivery.dto.GoongPlaceSuggestionResponse;
import com.hmp.sales.feature.delivery.dto.StoreInfoResponse;
import com.hmp.sales.feature.delivery.service.DeliveryService;
import com.hmp.sales.feature.delivery.service.GoongMapService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Triển khai {@link GoongMapService} giao tiếp với Goong REST API qua {@link RestClient},
 * tích hợp bộ nhớ đệm Redis 24h và giới hạn tần suất theo IP (Rate Limiting).
 */
@Service
public class GoongMapServiceImpl implements GoongMapService {

    private static final Logger log = LoggerFactory.getLogger(GoongMapServiceImpl.class);

    private static final int MIN_QUERY_LENGTH = 2;
    private static final int MAX_QUERY_LENGTH = 250;
    private static final int AUTOCOMPLETE_LIMIT = 6;
    private static final String CACHE_PLACE_PREFIX = "goong:place:";
    private static final String CACHE_GEOCODE_PREFIX = "goong:geocode:";
    private static final String RATE_LIMIT_PREFIX = "goong:ratelimit:";

    private final AppProperties appProperties;
    private final DeliveryService deliveryService;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    /**
     * Khởi tạo dịch vụ Goong Map với RestClient có cấu hình timeout an toàn (5 giây).
     *
     * @param appProperties       cấu hình hệ thống
     * @param deliveryService     dịch vụ thông tin vị trí xưởng
     * @param stringRedisTemplate kết nối Redis cho cache và rate limit
     * @param objectMapper        bộ chuyển đổi JSON
     */
    @Autowired
    public GoongMapServiceImpl(
            AppProperties appProperties,
            DeliveryService deliveryService,
            @Autowired(required = false) StringRedisTemplate stringRedisTemplate,
            @Autowired(required = false) ObjectMapper objectMapper
    ) {
        this(
                appProperties,
                deliveryService,
                stringRedisTemplate,
                objectMapper != null ? objectMapper : new ObjectMapper(),
                buildDefaultRestClient()
        );
    }

    /**
     * Khởi tạo dịch vụ Goong Map với RestClient tùy chỉnh phục vụ kiểm thử đơn vị.
     *
     * @param appProperties       cấu hình hệ thống
     * @param deliveryService     dịch vụ thông tin vị trí xưởng
     * @param stringRedisTemplate kết nối Redis
     * @param objectMapper        bộ chuyển đổi JSON
     * @param restClient          HTTP RestClient
     */
    public GoongMapServiceImpl(
            AppProperties appProperties,
            DeliveryService deliveryService,
            StringRedisTemplate stringRedisTemplate,
            ObjectMapper objectMapper,
            RestClient restClient
    ) {
        this.appProperties = appProperties;
        this.deliveryService = deliveryService;
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
        this.restClient = restClient;
    }

    private static RestClient buildDefaultRestClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(4));
        factory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(factory).build();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<GoongPlaceSuggestionResponse> autocompletePlaces(String input, String sessionToken, String clientIp) {
        String cleanInput = sanitizeInput(input);
        if (cleanInput.length() < MIN_QUERY_LENGTH || !isGoongConfigured()) {
            return List.of();
        }

        enforceRateLimit(clientIp);
        StoreInfoResponse store = deliveryService.getStoreInfo();
        int radiusMeters = store.maxRadiusKm() != null
                ? store.maxRadiusKm().multiply(BigDecimal.valueOf(1500)).intValue()
                : 35000;

        UriComponentsBuilder builder = UriComponentsBuilder
                .fromUriString(getBaseUrl() + "/place/autocomplete")
                .queryParam("api_key", getApiKey())
                .queryParam("input", cleanInput)
                .queryParam("limit", AUTOCOMPLETE_LIMIT);

        if (store.storeLatitude() != null && store.storeLongitude() != null) {
            builder.queryParam("location", store.storeLatitude() + "," + store.storeLongitude());
            builder.queryParam("radius", Math.max(radiusMeters, 10000));
        }
        if (hasText(sessionToken)) {
            builder.queryParam("sessiontoken", sessionToken.trim());
        }

        Optional<JsonNode> rootOpt = executeGetJson(builder.build().encode().toUri(), "autocomplete");
        return rootOpt.map(this::parseAutocompletePredictions).orElse(List.of());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<GoongLocationResponse> getPlaceDetail(String placeId, String sessionToken, String clientIp) {
        String cleanId = sanitizeInput(placeId);
        if (cleanId.isEmpty() || !isGoongConfigured()) {
            return Optional.empty();
        }

        String cacheKey = CACHE_PLACE_PREFIX + sha256Hex(cleanId);
        Optional<GoongLocationResponse> cached = readCachedLocation(cacheKey);
        if (cached.isPresent()) {
            return cached;
        }

        enforceRateLimit(clientIp);
        UriComponentsBuilder builder = UriComponentsBuilder
                .fromUriString(getBaseUrl() + "/place/detail")
                .queryParam("api_key", getApiKey())
                .queryParam("place_id", cleanId);
        if (hasText(sessionToken)) {
            builder.queryParam("sessiontoken", sessionToken.trim());
        }

        Optional<GoongLocationResponse> result = executeGetJson(builder.build().encode().toUri(), "place-detail")
                .flatMap(this::parsePlaceDetailResult);
        result.ifPresent(loc -> writeCachedLocation(cacheKey, loc));
        return result;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<GoongLocationResponse> geocodeWithFallback(
            String detail,
            String ward,
            String district,
            String province,
            String clientIp
    ) {
        String cleanDetail = sanitizeInput(detail);
        String cleanWard = sanitizeInput(ward);
        String cleanDistrict = sanitizeInput(district);
        String cleanProvince = sanitizeInput(province);

        String tier1Query = joinParts(cleanDetail, cleanWard, cleanDistrict, cleanProvince);
        if (tier1Query.length() < MIN_QUERY_LENGTH || !isGoongConfigured()) {
            return Optional.empty();
        }

        Optional<GoongLocationResponse> tier1 = queryGeocodeSingleTier(tier1Query, "NONE", null, clientIp);
        if (tier1.isPresent()) {
            return tier1;
        }

        // Tầng 1b: Với địa danh nông thôn (chợ, đình, chùa, trường học), thử tìm qua Place Autocomplete + Place Detail trước khi lùi về tâm Xã
        if (hasText(cleanDetail)) {
            Optional<GoongLocationResponse> poiMatch = tryResolveViaPlaceSearch(tier1Query, clientIp);
            if (poiMatch.isPresent()) {
                return poiMatch;
            }
        }

        if (hasText(cleanDetail) && hasText(cleanWard)) {
            String wardQuery = joinParts(cleanWard, cleanDistrict, cleanProvince);
            Optional<GoongLocationResponse> tier2 = queryGeocodeSingleTier(wardQuery, "WARD", cleanDetail, clientIp);
            if (tier2.isPresent()) {
                return tier2;
            }
        }

        if ((hasText(cleanDetail) || hasText(cleanWard)) && hasText(cleanDistrict)) {
            String districtQuery = joinParts(cleanDistrict, cleanProvince);
            String hint = hasText(cleanDetail) ? cleanDetail : cleanWard;
            return queryGeocodeSingleTier(districtQuery, "DISTRICT", hint, clientIp);
        }

        return Optional.empty();
    }

    private Optional<GoongLocationResponse> queryGeocodeSingleTier(
            String query,
            String fallbackLevel,
            String landmarkHint,
            String clientIp
    ) {
        if (query.length() < MIN_QUERY_LENGTH) {
            return Optional.empty();
        }
        String normalizedKey = query.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        String cacheKey = CACHE_GEOCODE_PREFIX + sha256Hex(normalizedKey);

        Optional<GoongLocationResponse> cached = readCachedLocation(cacheKey);
        if (cached.isPresent()) {
            GoongLocationResponse c = cached.get();
            return Optional.of(new GoongLocationResponse(
                    c.placeId(), c.address(), c.lat(), c.lng(), fallbackLevel, landmarkHint));
        }

        enforceRateLimit(clientIp);
        URI uri = UriComponentsBuilder
                .fromUriString(getBaseUrl() + "/geocode")
                .queryParam("api_key", getApiKey())
                .queryParam("address", query)
                .build()
                .encode()
                .toUri();

        Optional<GoongLocationResponse> parsed = executeGetJson(uri, "geocode")
                .flatMap(root -> parseBestGeocodeResult(root, fallbackLevel, landmarkHint));
        parsed.ifPresent(loc -> writeCachedLocation(cacheKey, loc));
        return parsed;
    }

    private Optional<GoongLocationResponse> tryResolveViaPlaceSearch(String fullQuery, String clientIp) {
        List<GoongPlaceSuggestionResponse> suggestions = autocompletePlaces(fullQuery, null, clientIp);
        if (suggestions.isEmpty()) {
            return Optional.empty();
        }
        return getPlaceDetail(suggestions.getFirst().placeId(), null, clientIp);
    }

    private List<GoongPlaceSuggestionResponse> parseAutocompletePredictions(JsonNode root) {
        JsonNode predictions = root.path("predictions");
        if (!predictions.isArray()) {
            return List.of();
        }
        List<GoongPlaceSuggestionResponse> result = new ArrayList<>();
        for (JsonNode node : predictions) {
            String placeId = node.path("place_id").asText("");
            String description = node.path("description").asText("");
            if (placeId.isBlank() || description.isBlank()) {
                continue;
            }
            JsonNode formatting = node.path("structured_formatting");
            String mainText = formatting.path("main_text").asText(description);
            String secondaryText = formatting.path("secondary_text").asText("");
            result.add(new GoongPlaceSuggestionResponse(placeId, description, mainText, secondaryText));
        }
        return result;
    }

    private Optional<GoongLocationResponse> parsePlaceDetailResult(JsonNode root) {
        JsonNode res = root.path("result");
        JsonNode loc = res.path("geometry").path("location");
        if (!loc.hasNonNull("lat") || !loc.hasNonNull("lng")) {
            return Optional.empty();
        }
        double lat = loc.get("lat").asDouble();
        double lng = loc.get("lng").asDouble();
        if (!isValidVietnamCoordinate(lat, lng)) {
            return Optional.empty();
        }
        String address = res.path("formatted_address").asText(res.path("name").asText(""));
        String placeId = res.path("place_id").asText("");
        return Optional.of(new GoongLocationResponse(placeId, address, lat, lng, "NONE", null));
    }

    private Optional<GoongLocationResponse> parseBestGeocodeResult(
            JsonNode root,
            String fallbackLevel,
            String landmarkHint
    ) {
        JsonNode results = root.path("results");
        if (!results.isArray() || results.isEmpty()) {
            return Optional.empty();
        }
        StoreInfoResponse store = deliveryService.getStoreInfo();
        List<GoongLocationResponse> candidates = new ArrayList<>();

        for (JsonNode item : results) {
            JsonNode loc = item.path("geometry").path("location");
            if (!loc.hasNonNull("lat") || !loc.hasNonNull("lng")) {
                continue;
            }
            double lat = loc.get("lat").asDouble();
            double lng = loc.get("lng").asDouble();
            if (!isValidVietnamCoordinate(lat, lng)) {
                continue;
            }
            String placeId = item.path("place_id").asText("");
            String address = item.path("formatted_address").asText("");
            candidates.add(new GoongLocationResponse(placeId, address, lat, lng, fallbackLevel, landmarkHint));
        }

        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        if (store.storeLatitude() == null || store.storeLongitude() == null || candidates.size() == 1) {
            return Optional.of(candidates.getFirst());
        }
        return candidates.stream()
                .min(Comparator.comparing(c -> GeoUtils.calculateDistanceKm(
                        store.storeLatitude(),
                        store.storeLongitude(),
                        BigDecimal.valueOf(c.lat()),
                        BigDecimal.valueOf(c.lng()))));
    }

    private Optional<JsonNode> executeGetJson(URI uri, String actionName) {
        try {
            String body = restClient.get().uri(uri).retrieve().body(String.class);
            if (body == null || body.isBlank()) {
                return Optional.empty();
            }
            JsonNode root = objectMapper.readTree(body);
            String status = root.path("status").asText("OK");
            if (!"OK".equalsIgnoreCase(status) && !"ZERO_RESULTS".equalsIgnoreCase(status)) {
                log.warn("[GoongMapService] Goong {} trả trạng thái không thành công: status={}", actionName, status);
                return Optional.empty();
            }
            return Optional.of(root);
        } catch (Exception ex) {
            log.warn("[GoongMapService] Lỗi khi gọi Goong {}: {}", actionName, ex.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private void enforceRateLimit(String clientIp) {
        if (stringRedisTemplate == null) {
            return;
        }
        String safeIp = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp.trim();
        String key = RATE_LIMIT_PREFIX + safeIp;
        int maxPerMinute = appProperties.goong().rateLimitPerMinute();
        Long count;
        try {
            count = stringRedisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                stringRedisTemplate.expire(key, Duration.ofSeconds(60));
            }
        } catch (Exception ex) {
            log.debug("[GoongMapService] Bỏ qua kiểm tra rate-limit do Redis không phản hồi.");
            return;
        }
        if (count != null && count > maxPerMinute) {
            throw new BusinessRuleException(
                    "Quý khách tìm kiếm địa chỉ quá nhanh. Vui lòng đợi ít giây hoặc kéo thả ghim trực tiếp trên bản đồ.");
        }
    }

    private Optional<GoongLocationResponse> readCachedLocation(String key) {
        if (stringRedisTemplate == null) {
            return Optional.empty();
        }
        try {
            String json = stringRedisTemplate.opsForValue().get(key);
            if (json == null || json.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(json, GoongLocationResponse.class));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private void writeCachedLocation(String key, GoongLocationResponse value) {
        if (stringRedisTemplate == null || value == null) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(value);
            Duration ttl = Duration.ofHours(appProperties.goong().cacheTtlHours());
            stringRedisTemplate.opsForValue().set(key, json, ttl);
        } catch (Exception ex) {
            log.debug("[GoongMapService] Không thể ghi cache Redis cho khóa {}", key);
        }
    }

    private boolean isGoongConfigured() {
        return appProperties != null
                && appProperties.goong() != null
                && appProperties.goong().enabled()
                && hasText(appProperties.goong().apiKey());
    }

    private String getApiKey() {
        return appProperties.goong().apiKey().trim();
    }

    private String getBaseUrl() {
        String url = appProperties.goong().baseUrl().trim();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String sanitizeInput(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.length() > MAX_QUERY_LENGTH) {
            return trimmed.substring(0, MAX_QUERY_LENGTH);
        }
        return trimmed;
    }

    private static String joinParts(String... parts) {
        return Stream.of(parts)
                .filter(GoongMapServiceImpl::hasText)
                .map(String::trim)
                .collect(Collectors.joining(", "));
    }

    private static boolean hasText(String s) {
        return s != null && !s.trim().isEmpty();
    }

    private static boolean isValidVietnamCoordinate(double lat, double lng) {
        return !Double.isNaN(lat) && !Double.isNaN(lng)
                && lat >= 8.0 && lat <= 24.5
                && lng >= 101.5 && lng <= 110.5;
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }
}
