package com.hmp.sales.feature.product.listener;

import com.hmp.sales.feature.notification.event.OrderStatusChangedEvent;
import com.hmp.sales.feature.order.entity.OrderItem;
import com.hmp.sales.feature.order.entity.OrderStatus;
import com.hmp.sales.feature.order.repository.OrderItemRepository;
import com.hmp.sales.feature.product.entity.Product;
import com.hmp.sales.feature.product.entity.ProductStats;
import com.hmp.sales.feature.product.repository.ProductRepository;
import com.hmp.sales.feature.product.repository.ProductStatsRepository;
import com.hmp.sales.feature.product.service.ProductRecommendationCacheService;
import com.hmp.sales.feature.search.dto.SearchResourceType;
import com.hmp.sales.feature.search.event.SearchIndexInvalidationEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Listener cập nhật thống kê độ phổ biến sản phẩm ({@code product_stats}) và xóa cache Redis
 * khi có sự kiện tạo/hủy/hoàn tác hủy đơn hàng hoặc thay đổi dữ liệu sản phẩm.
 */
@Slf4j
@Component
public class ProductStatsAndCacheEventListener {

    private final OrderItemRepository orderItemRepository;
    private final ProductRepository productRepository;
    private final ProductStatsRepository productStatsRepository;
    private final ProductRecommendationCacheService recommendationCacheService;

    /**
     * Khởi tạo listener với các repository và cache service.
     */
    @Autowired
    public ProductStatsAndCacheEventListener(
            OrderItemRepository orderItemRepository,
            ProductRepository productRepository,
            ProductStatsRepository productStatsRepository,
            @Autowired(required = false) ProductRecommendationCacheService recommendationCacheService) {
        this.orderItemRepository = orderItemRepository;
        this.productRepository = productRepository;
        this.productStatsRepository = productStatsRepository;
        this.recommendationCacheService = recommendationCacheService;
    }

    /**
     * Cập nhật {@code product_stats} và xóa cache gợi ý sau khi giao dịch đơn hàng commit thành công.
     *
     * @param event sự kiện thay đổi trạng thái đơn hàng
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleOrderStatusChanged(OrderStatusChangedEvent event) {
        if (event == null || event.orderId() == null) {
            return;
        }

        try {
            boolean isNewActiveOrder = event.fromStatus() == null && event.toStatus() != OrderStatus.CANCELLED;
            boolean isUndoCancel = event.fromStatus() == OrderStatus.CANCELLED
                    && event.toStatus() != null
                    && event.toStatus() != OrderStatus.CANCELLED;
            boolean isCancelled = event.fromStatus() != null
                    && event.fromStatus() != OrderStatus.CANCELLED
                    && event.toStatus() == OrderStatus.CANCELLED;

            if (!isNewActiveOrder && !isUndoCancel && !isCancelled) {
                return;
            }

            int deltaOrder = isCancelled ? -1 : 1;
            updateStatsForOrder(event.orderId(), deltaOrder);

            if (recommendationCacheService != null) {
                recommendationCacheService.evictGuest();
                if (event.customerId() != null) {
                    recommendationCacheService.evictUser(event.customerId());
                }
            }
        } catch (Exception e) {
            log.warn("[ProductStatsListener] Lỗi cập nhật product_stats cho orderId={}: {}",
                    event.orderId(), e.getMessage());
        }
    }

    /**
     * Xóa cache gợi ý sản phẩm khi dữ liệu sản phẩm thay đổi (thêm/sửa/xóa/khóa/mở khóa).
     *
     * @param event sự kiện làm mới chỉ mục tìm kiếm
     */
    @EventListener
    public void handleSearchIndexInvalidation(SearchIndexInvalidationEvent event) {
        if (event != null && event.type() == SearchResourceType.PRODUCT && recommendationCacheService != null) {
            recommendationCacheService.evictAll();
        }
    }

    private void updateStatsForOrder(Long orderId, int deltaOrder) {
        List<OrderItem> items = orderItemRepository.findByOrderIdAndIsDeletedFalse(orderId);
        if (items == null || items.isEmpty()) {
            return;
        }

        Map<Long, BigDecimal> quantityByProduct = new LinkedHashMap<>();
        for (OrderItem item : items) {
            if (item.getProduct() == null || item.getProduct().getId() == null) {
                continue;
            }
            BigDecimal qty = item.getQuantity() != null ? item.getQuantity() : BigDecimal.ZERO;
            quantityByProduct.merge(item.getProduct().getId(), qty, BigDecimal::add);
        }

        Instant now = Instant.now();
        for (Map.Entry<Long, BigDecimal> entry : quantityByProduct.entrySet()) {
            Long productId = entry.getKey();
            BigDecimal deltaQty = entry.getValue();

            ProductStats stats = productStatsRepository.findById(productId).orElse(null);
            if (stats == null) {
                if (deltaOrder <= 0) {
                    continue;
                }
                Product product = productRepository.findById(productId).orElse(null);
                if (product == null) {
                    continue;
                }
                stats = ProductStats.builder()
                        .product(product)
                        .orderCount(1L)
                        .totalQuantity(deltaQty.max(BigDecimal.ZERO))
                        .lastOrderedAt(now)
                        .build();
            } else {
                long nextCount = Math.max(0L, stats.getOrderCount() + deltaOrder);
                BigDecimal nextQty = deltaOrder > 0
                        ? stats.getTotalQuantity().add(deltaQty)
                        : stats.getTotalQuantity().subtract(deltaQty).max(BigDecimal.ZERO);
                stats.setOrderCount(nextCount);
                stats.setTotalQuantity(nextQty);
                if (deltaOrder > 0) {
                    stats.setLastOrderedAt(now);
                }
            }
            productStatsRepository.save(stats);
        }
    }
}
