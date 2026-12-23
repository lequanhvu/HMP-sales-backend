package com.hmp.sales.feature.product.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Service quản lý Redis Cache cho danh sách ID sản phẩm đã xếp hạng (cá nhân hóa &amp; khách vãng lai).
 * <p>
 * Chỉ lưu danh sách {@code productId} theo thứ tự ưu tiên; việc áp dụng quyền xem giá
 * {@code PRODUCT_PRICE_VIEW} được thực hiện độc lập khi map DTO nhằm tránh rò rỉ dữ liệu giá.
 */
@Slf4j
@Service
public class ProductRecommendationCacheService {

    private static final String GUEST_KEY = "rec:guest:product_ids";
    private static final String USER_KEY_PREFIX = "rec:user:";
    private static final String USER_KEY_SUFFIX = ":product_ids";
    private static final Duration GUEST_TTL = Duration.ofMinutes(10);
    private static final Duration USER_TTL = Duration.ofMinutes(3);

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * Khởi tạo service với StringRedisTemplate tùy chọn (tương thích unit test không có Redis).
     *
     * @param stringRedisTemplate template thao tác Redis
     */
    @Autowired
    public ProductRecommendationCacheService(@Autowired(required = false) StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * Lấy danh sách productId đã xếp hạng cho khách vãng lai từ Redis.
     *
     * @return danh sách productId hoặc {@code null} nếu cache miss / Redis không khả dụng
     */
    public List<Long> getGuestProductIds() {
        return getIds(GUEST_KEY);
    }

    /**
     * Lưu danh sách productId đã xếp hạng cho khách vãng lai vào Redis.
     *
     * @param productIds danh sách productId
     */
    public void saveGuestProductIds(List<Long> productIds) {
        saveIds(GUEST_KEY, productIds, GUEST_TTL);
    }

    /**
     * Xóa cache danh sách sản phẩm dành cho khách vãng lai.
     */
    public void evictGuest() {
        if (stringRedisTemplate == null) {
            return;
        }
        try {
            stringRedisTemplate.delete(GUEST_KEY);
        } catch (Exception e) {
            log.debug("[RecommendationCache] Không thể xóa guest cache: {}", e.getMessage());
        }
    }

    /**
     * Lấy danh sách productId đã xếp hạng cho người dùng cụ thể từ Redis.
     *
     * @param userId ID người dùng
     * @return danh sách productId hoặc {@code null} nếu cache miss / Redis không khả dụng
     */
    public List<Long> getUserProductIds(Long userId) {
        if (userId == null) {
            return null;
        }
        return getIds(buildUserKey(userId));
    }

    /**
     * Lưu danh sách productId đã xếp hạng cho người dùng cụ thể vào Redis.
     *
     * @param userId     ID người dùng
     * @param productIds danh sách productId
     */
    public void saveUserProductIds(Long userId, List<Long> productIds) {
        if (userId == null) {
            return;
        }
        saveIds(buildUserKey(userId), productIds, USER_TTL);
    }

    /**
     * Xóa cache danh sách sản phẩm của một người dùng cụ thể.
     *
     * @param userId ID người dùng
     */
    public void evictUser(Long userId) {
        if (stringRedisTemplate == null || userId == null) {
            return;
        }
        try {
            stringRedisTemplate.delete(buildUserKey(userId));
        } catch (Exception e) {
            log.debug("[RecommendationCache] Không thể xóa user cache userId={}: {}", userId, e.getMessage());
        }
    }

    /**
     * Xóa toàn bộ cache gợi ý sản phẩm (guest và tất cả user) khi danh mục sản phẩm thay đổi.
     */
    public void evictAll() {
        if (stringRedisTemplate == null) {
            return;
        }
        try {
            stringRedisTemplate.delete(GUEST_KEY);
            Set<String> userKeys = stringRedisTemplate.keys(USER_KEY_PREFIX + "*" + USER_KEY_SUFFIX);
            if (userKeys != null && !userKeys.isEmpty()) {
                stringRedisTemplate.delete(userKeys);
            }
        } catch (Exception e) {
            log.debug("[RecommendationCache] Không thể xóa toàn bộ cache: {}", e.getMessage());
        }
    }

    private String buildUserKey(Long userId) {
        return USER_KEY_PREFIX + userId + USER_KEY_SUFFIX;
    }

    private List<Long> getIds(String key) {
        if (stringRedisTemplate == null) {
            return null;
        }
        try {
            String raw = stringRedisTemplate.opsForValue().get(key);
            if (raw == null) {
                return null;
            }
            if (raw.isBlank()) {
                return List.of();
            }
            String[] parts = raw.split(",");
            List<Long> ids = new ArrayList<>(parts.length);
            for (String part : parts) {
                if (!part.isBlank()) {
                    ids.add(Long.parseLong(part.trim()));
                }
            }
            return ids;
        } catch (Exception e) {
            log.debug("[RecommendationCache] Lỗi đọc cache key={}: {}", key, e.getMessage());
            return null;
        }
    }

    private void saveIds(String key, List<Long> productIds, Duration ttl) {
        if (stringRedisTemplate == null || productIds == null) {
            return;
        }
        try {
            String serialized = productIds.stream()
                    .map(String::valueOf)
                    .collect(java.util.stream.Collectors.joining(","));
            stringRedisTemplate.opsForValue().set(key, serialized, ttl);
        } catch (Exception e) {
            log.debug("[RecommendationCache] Lỗi ghi cache key={}: {}", key, e.getMessage());
        }
    }
}
