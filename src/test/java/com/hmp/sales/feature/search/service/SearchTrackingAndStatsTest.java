package com.hmp.sales.feature.search.service;

import com.hmp.sales.feature.notification.event.OrderStatusChangedEvent;
import com.hmp.sales.feature.order.entity.OrderItem;
import com.hmp.sales.feature.order.entity.OrderStatus;
import com.hmp.sales.feature.order.repository.OrderItemRepository;
import com.hmp.sales.feature.product.entity.Product;
import com.hmp.sales.feature.product.entity.ProductStats;
import com.hmp.sales.feature.product.entity.ProductStatus;
import com.hmp.sales.feature.product.listener.ProductStatsAndCacheEventListener;
import com.hmp.sales.feature.product.repository.ProductRepository;
import com.hmp.sales.feature.product.repository.ProductStatsRepository;
import com.hmp.sales.feature.product.service.ProductRecommendationCacheService;
import com.hmp.sales.feature.search.entity.UserProductSearchHistory;
import com.hmp.sales.feature.search.repository.UserProductSearchHistoryRepository;
import com.hmp.sales.feature.search.service.impl.SearchTrackingServiceImpl;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Kiểm thử đơn vị cho {@link SearchTrackingServiceImpl} và {@link ProductStatsAndCacheEventListener}.
 */
@ExtendWith(MockitoExtension.class)
class SearchTrackingAndStatsTest {

    @Mock private UserProductSearchHistoryRepository searchHistoryRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProductRepository productRepository;
    @Mock private ProductRecommendationCacheService recommendationCacheService;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private ProductStatsRepository productStatsRepository;

    private SearchTrackingServiceImpl searchTrackingService;
    private ProductStatsAndCacheEventListener statsListener;

    @BeforeEach
    void setUp() {
        searchTrackingService = new SearchTrackingServiceImpl(
                searchHistoryRepository, userRepository, productRepository, recommendationCacheService);
        statsListener = new ProductStatsAndCacheEventListener(
                orderItemRepository, productRepository, productStatsRepository, recommendationCacheService);
    }

    @Test
    @DisplayName("trackProductClick - Khách vãng lai (userId null) -> bỏ qua an toàn")
    void trackProductClick_guest_doesNothing() {
        searchTrackingService.trackProductClick(null, 10L, "tôn");
        verify(searchHistoryRepository, never()).save(any());
        verify(recommendationCacheService, never()).evictUser(any());
    }

    @Test
    @DisplayName("trackProductClick - Lần đầu click sản phẩm -> tạo mới và xóa cache user")
    void trackProductClick_newEntry_savesAndEvictsCache() {
        Product product = Product.builder().id(10L).status(ProductStatus.ACTIVE).isDeleted(false).build();
        User user = User.builder().id(5L).build();
        when(productRepository.findByIdAndIsDeletedFalse(10L)).thenReturn(Optional.of(product));
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(searchHistoryRepository.findByUserIdAndProductId(5L, 10L)).thenReturn(Optional.empty());

        searchTrackingService.trackProductClick(5L, 10L, "  Tôn Hoa Sen  ");

        ArgumentCaptor<UserProductSearchHistory> captor = ArgumentCaptor.forClass(UserProductSearchHistory.class);
        verify(searchHistoryRepository).save(captor.capture());
        assertEquals("Tôn Hoa Sen", captor.getValue().getLastKeyword());
        assertEquals(1, captor.getValue().getSearchCount());
        verify(recommendationCacheService).evictUser(5L);
    }

    @Test
    @DisplayName("trackProductClick - Click lại sản phẩm cũ -> tăng searchCount và cập nhật keyword")
    void trackProductClick_existingEntry_incrementsCount() {
        Product product = Product.builder().id(10L).status(ProductStatus.ACTIVE).isDeleted(false).build();
        User user = User.builder().id(5L).build();
        UserProductSearchHistory existing = UserProductSearchHistory.builder()
                .id(1L).user(user).product(product).searchCount(2).lastKeyword("cũ").build();

        when(productRepository.findByIdAndIsDeletedFalse(10L)).thenReturn(Optional.of(product));
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(searchHistoryRepository.findByUserIdAndProductId(5L, 10L)).thenReturn(Optional.of(existing));

        searchTrackingService.trackProductClick(5L, 10L, "mới");

        assertEquals(3, existing.getSearchCount());
        assertEquals("mới", existing.getLastKeyword());
        verify(searchHistoryRepository).save(existing);
        verify(recommendationCacheService).evictUser(5L);
    }

    @Test
    @DisplayName("handleOrderStatusChanged - Đơn mới -> tăng product_stats và xóa cache guest + user")
    void handleOrderStatusChanged_newOrder_incrementsStatsAndEvictsCache() {
        Product product = Product.builder().id(10L).build();
        OrderItem item = OrderItem.builder().product(product).quantity(new BigDecimal("3")).build();
        when(orderItemRepository.findByOrderIdAndIsDeletedFalse(99L)).thenReturn(List.of(item));
        when(productStatsRepository.findById(10L)).thenReturn(Optional.empty());
        when(productRepository.findById(10L)).thenReturn(Optional.of(product));

        statsListener.handleOrderStatusChanged(
                new OrderStatusChangedEvent(99L, 5L, null, OrderStatus.PENDING, 5L));

        ArgumentCaptor<ProductStats> captor = ArgumentCaptor.forClass(ProductStats.class);
        verify(productStatsRepository).save(captor.capture());
        assertEquals(1L, captor.getValue().getOrderCount());
        assertEquals(new BigDecimal("3"), captor.getValue().getTotalQuantity());
        verify(recommendationCacheService).evictGuest();
        verify(recommendationCacheService).evictUser(5L);
    }

    @Test
    @DisplayName("handleOrderStatusChanged - Hủy đơn -> giảm product_stats không âm")
    void handleOrderStatusChanged_cancelOrder_decrementsStatsSafely() {
        Product product = Product.builder().id(10L).build();
        OrderItem item = OrderItem.builder().product(product).quantity(new BigDecimal("5")).build();
        ProductStats existing = ProductStats.builder()
                .productId(10L).product(product).orderCount(1L).totalQuantity(new BigDecimal("3")).build();

        when(orderItemRepository.findByOrderIdAndIsDeletedFalse(99L)).thenReturn(List.of(item));
        when(productStatsRepository.findById(10L)).thenReturn(Optional.of(existing));

        statsListener.handleOrderStatusChanged(
                new OrderStatusChangedEvent(99L, 5L, OrderStatus.PENDING, OrderStatus.CANCELLED, 5L));

        assertEquals(0L, existing.getOrderCount());
        assertEquals(BigDecimal.ZERO, existing.getTotalQuantity());
        verify(productStatsRepository).save(existing);
        verify(recommendationCacheService).evictGuest();
        verify(recommendationCacheService).evictUser(5L);
    }
}
