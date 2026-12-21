package com.hmp.sales.feature.order.service;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.feature.debt.repository.CustomerDebtRepository;
import com.hmp.sales.feature.notification.event.OrderStatusChangedEvent;
import com.hmp.sales.feature.order.dto.ManagerCreateOrderRequest;
import com.hmp.sales.feature.order.dto.OrderDetailResponse;
import com.hmp.sales.feature.order.dto.OrderItemRequest;
import com.hmp.sales.feature.order.entity.DeliveryMethod;
import com.hmp.sales.feature.order.entity.Order;
import com.hmp.sales.feature.order.entity.OrderItem;
import com.hmp.sales.feature.order.entity.OrderStatus;
import com.hmp.sales.feature.order.entity.OrderStatusHistory;
import com.hmp.sales.feature.order.repository.OrderItemRepository;
import com.hmp.sales.feature.order.repository.OrderRepository;
import com.hmp.sales.feature.order.repository.OrderStatusHistoryRepository;
import com.hmp.sales.feature.order.service.impl.ManagerOrderServiceImpl;
import com.hmp.sales.feature.product.entity.Color;
import com.hmp.sales.feature.product.entity.ColorStatus;
import com.hmp.sales.feature.product.entity.Product;
import com.hmp.sales.feature.product.entity.ProductPrice;
import com.hmp.sales.feature.product.entity.ProductStatus;
import com.hmp.sales.feature.product.entity.ProductVariant;
import com.hmp.sales.feature.product.entity.Unit;
import com.hmp.sales.feature.product.entity.UnitStatus;
import com.hmp.sales.feature.product.entity.VariantStatus;
import com.hmp.sales.feature.product.repository.ColorRepository;
import com.hmp.sales.feature.product.repository.ProductColorRepository;
import com.hmp.sales.feature.product.repository.ProductPriceRepository;
import com.hmp.sales.feature.product.repository.ProductRepository;
import com.hmp.sales.feature.product.repository.ProductVariantRepository;
import com.hmp.sales.feature.product.repository.UnitRepository;
import com.hmp.sales.feature.systemlog.event.SystemAuditEvent;
import com.hmp.sales.feature.user.entity.Role;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ManagerCreateOrderServiceTest {

    @Mock private OrderRepository orderRepository;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private OrderStatusHistoryRepository orderStatusHistoryRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProductPriceRepository productPriceRepository;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private CustomerDebtRepository customerDebtRepository;
    @Mock private ProductRepository productRepository;
    @Mock private ProductVariantRepository productVariantRepository;
    @Mock private ColorRepository colorRepository;
    @Mock private UnitRepository unitRepository;
    @Mock private ProductColorRepository productColorRepository;

    private ManagerOrderServiceImpl managerOrderService;

    private User staff;
    private User customer;
    private Product product;
    private ProductVariant variant;
    private Color color;
    private Unit unit;

    @BeforeEach
    void setUp() {
        managerOrderService = new ManagerOrderServiceImpl(
                orderRepository, orderItemRepository, orderStatusHistoryRepository,
                userRepository, productPriceRepository, eventPublisher, customerDebtRepository,
                productRepository, productVariantRepository, colorRepository, unitRepository,
                productColorRepository);

        staff = User.builder()
                .id(2L).fullName("Quản lý A").email("manager@hmp.vn")
                .role(Role.builder().roleCode(RoleCode.MANAGER).build())
                .isDeleted(false).build();

        customer = User.builder()
                .id(10L).fullName("Khách B").email("khachb@hmp.vn").phone("0901111111")
                .role(Role.builder().roleCode(RoleCode.CUSTOMER).build())
                .isDeleted(false).build();

        product = Product.builder()
                .id(100L).productName("Tôn Hoa Sen").status(ProductStatus.ACTIVE).isDeleted(false).build();
        variant = ProductVariant.builder()
                .id(200L).product(product).variantCode("HS-045").status(VariantStatus.ACTIVE).isDeleted(false).build();
        color = Color.builder()
                .id(300L).colorName("Xanh dương").status(ColorStatus.ACTIVE).isDeleted(false).build();
        unit = Unit.builder()
                .id(400L).unitName("Mét").status(UnitStatus.ACTIVE).isDeleted(false).build();
    }

    @Test
    @DisplayName("Quản lý tạo đơn hàng hộ khách thành công với createdBy và receiverPhone độc lập")
    void createOrderForCustomer_success() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(staff));
        when(userRepository.findById(10L)).thenReturn(Optional.of(customer));
        when(productRepository.findById(100L)).thenReturn(Optional.of(product));
        when(productVariantRepository.findById(200L)).thenReturn(Optional.of(variant));
        when(colorRepository.findByIdAndIsDeletedFalse(300L)).thenReturn(Optional.of(color));
        when(productColorRepository.existsByVariantIdAndColorId(200L, 300L)).thenReturn(true);
        when(unitRepository.findByIdAndIsDeletedFalse(400L)).thenReturn(Optional.of(unit));
        when(productPriceRepository.existsByVariantIdAndUnitId(200L, 400L)).thenReturn(true);
        when(productPriceRepository.findByVariantIdAndUnitId(200L, 400L))
                .thenReturn(Optional.of(ProductPrice.builder().price(100000).build()));

        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            if (o.getId() == null) o.setId(50L);
            return o;
        });
        when(orderItemRepository.save(any(OrderItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(orderStatusHistoryRepository.save(any(OrderStatusHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        ManagerCreateOrderRequest request = new ManagerCreateOrderRequest(
                10L, "Người nhận hộ", "0988888888", "Số 10 Đường Láng",
                DeliveryMethod.SHIPPING, "Giao buổi sáng",
                List.of(new OrderItemRequest(100L, 200L, 300L, 400L, BigDecimal.valueOf(2), new BigDecimal("5.5"), null)));

        OrderDetailResponse response = managerOrderService.createOrderForCustomer(2L, request);

        assertThat(response.orderId()).isEqualTo(50L);
        assertThat(response.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(response.receiverPhone()).isEqualTo("0988888888");
        assertThat(response.customer().userId()).isEqualTo(10L);
        assertThat(response.createdBy().userId()).isEqualTo(2L);
        assertThat(response.totalAmount()).isEqualTo(1_100_000L);

        verify(eventPublisher).publishEvent(any(OrderStatusChangedEvent.class));
        verify(eventPublisher).publishEvent(any(SystemAuditEvent.class));
    }

    @Test
    @DisplayName("Từ chối tạo đơn nếu sản phẩm đã ngừng kinh doanh")
    void createOrderForCustomer_inactiveProduct_throwsBusinessRule() {
        product.setStatus(ProductStatus.INACTIVE);
        when(userRepository.findById(2L)).thenReturn(Optional.of(staff));
        when(userRepository.findById(10L)).thenReturn(Optional.of(customer));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            o.setId(51L);
            return o;
        });
        when(productRepository.findById(100L)).thenReturn(Optional.of(product));

        ManagerCreateOrderRequest request = new ManagerCreateOrderRequest(
                10L, "Người nhận", "0988888888", "Hà Nội",
                DeliveryMethod.SHIPPING, null,
                List.of(new OrderItemRequest(100L, 200L, 300L, 400L, BigDecimal.ONE, new BigDecimal("5"), null)));

        assertThatThrownBy(() -> managerOrderService.createOrderForCustomer(2L, request))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("Ném ResourceNotFoundException khi không tìm thấy khách hàng")
    void createOrderForCustomer_customerNotFound_throwsNotFound() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(staff));
        when(userRepository.findById(999L)).thenReturn(Optional.empty());

        ManagerCreateOrderRequest request = new ManagerCreateOrderRequest(
                999L, "Người nhận", "0988888888", "Hà Nội",
                DeliveryMethod.SHIPPING, null,
                List.of(new OrderItemRequest(100L, 200L, 300L, 400L, BigDecimal.ONE, new BigDecimal("5"), null)));

        assertThatThrownBy(() -> managerOrderService.createOrderForCustomer(2L, request))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
