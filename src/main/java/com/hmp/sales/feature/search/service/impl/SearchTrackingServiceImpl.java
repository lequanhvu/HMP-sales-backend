package com.hmp.sales.feature.search.service.impl;

import com.hmp.sales.feature.product.entity.Product;
import com.hmp.sales.feature.product.entity.ProductStatus;
import com.hmp.sales.feature.product.repository.ProductRepository;
import com.hmp.sales.feature.product.service.ProductRecommendationCacheService;
import com.hmp.sales.feature.search.entity.UserProductSearchHistory;
import com.hmp.sales.feature.search.repository.UserProductSearchHistoryRepository;
import com.hmp.sales.feature.search.service.SearchTrackingService;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Triển khai ghi nhận lịch sử tìm kiếm sản phẩm của người dùng đã đăng nhập.
 */
@Slf4j
@Service
public class SearchTrackingServiceImpl implements SearchTrackingService {

    private final UserProductSearchHistoryRepository searchHistoryRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductRecommendationCacheService recommendationCacheService;

    /**
     * Khởi tạo SearchTrackingServiceImpl với các repository và cache service.
     */
    @Autowired
    public SearchTrackingServiceImpl(
            UserProductSearchHistoryRepository searchHistoryRepository,
            UserRepository userRepository,
            ProductRepository productRepository,
            @Autowired(required = false) ProductRecommendationCacheService recommendationCacheService) {
        this.searchHistoryRepository = searchHistoryRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.recommendationCacheService = recommendationCacheService;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void trackProductClick(Long userId, Long productId, String keyword) {
        if (userId == null || productId == null) {
            return;
        }

        Optional<Product> productOpt = productRepository.findByIdAndIsDeletedFalse(productId);
        if (productOpt.isEmpty() || productOpt.get().getStatus() != ProductStatus.ACTIVE) {
            return;
        }

        Optional<User> userOpt = userRepository.findById(userId);
        if (userOpt.isEmpty()) {
            return;
        }

        String normalizedKeyword = normalizeKeyword(keyword);
        Instant now = Instant.now();

        UserProductSearchHistory history = searchHistoryRepository.findByUserIdAndProductId(userId, productId)
                .orElse(null);

        if (history != null) {
            history.setSearchCount(history.getSearchCount() + 1);
            history.setLastSearchedAt(now);
            if (normalizedKeyword != null) {
                history.setLastKeyword(normalizedKeyword);
            }
            searchHistoryRepository.save(history);
        } else {
            UserProductSearchHistory newHistory = UserProductSearchHistory.builder()
                    .user(userOpt.get())
                    .product(productOpt.get())
                    .lastKeyword(normalizedKeyword)
                    .searchCount(1)
                    .lastSearchedAt(now)
                    .build();
            searchHistoryRepository.save(newHistory);
        }

        if (recommendationCacheService != null) {
            recommendationCacheService.evictUser(userId);
        }
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String trimmed = keyword.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > 250 ? trimmed.substring(0, 250) : trimmed;
    }
}
