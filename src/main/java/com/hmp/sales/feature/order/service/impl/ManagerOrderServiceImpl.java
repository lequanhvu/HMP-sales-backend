package com.hmp.sales.feature.order.service.impl;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.exception.InvalidOrderStateException;
import com.hmp.sales.common.exception.ResourceNotFoundException;
import com.hmp.sales.common.exception.UnauthorizedOperationException;
import com.hmp.sales.common.response.PageResponse;
import com.hmp.sales.common.util.AuditValueUtils;
import com.hmp.sales.common.util.DateUtils;
import com.hmp.sales.feature.debt.entity.CustomerDebt;
import com.hmp.sales.feature.debt.repository.CustomerDebtRepository;
import com.hmp.sales.feature.order.dto.CalculateOrderRequest;
import com.hmp.sales.feature.order.dto.CancelOrderRequest;
import com.hmp.sales.feature.order.dto.ManagerCreateOrderRequest;
import com.hmp.sales.feature.order.dto.ManagerOrderFilterRequest;
import com.hmp.sales.feature.order.dto.ManagerOrderStatsResponse;
import com.hmp.sales.feature.order.dto.ManagerOrderSummaryResponse;
import com.hmp.sales.feature.order.dto.ManagerUpdateOrderInfoRequest;
import com.hmp.sales.feature.order.dto.OrderDetailResponse;
import com.hmp.sales.feature.order.dto.OrderItemPriceRequest;
import com.hmp.sales.feature.order.dto.OrderItemRequest;
import com.hmp.sales.feature.order.dto.OrderItemResponse;
import com.hmp.sales.feature.order.dto.OrderPriceAuditSnapshot;
import com.hmp.sales.feature.order.dto.OrderStatusAuditSnapshot;
import com.hmp.sales.feature.order.dto.OrderStatusHistoryResponse;
import com.hmp.sales.feature.order.dto.UpdateOrderStatusRequest;
import com.hmp.sales.feature.order.entity.Order;
import com.hmp.sales.feature.order.entity.OrderItem;
import com.hmp.sales.feature.order.entity.OrderStatus;
import com.hmp.sales.feature.order.entity.OrderStatusHistory;
import com.hmp.sales.feature.order.repository.OrderItemRepository;
import com.hmp.sales.feature.order.repository.OrderRepository;
import com.hmp.sales.feature.order.repository.OrderSpecification;
import com.hmp.sales.feature.order.repository.OrderStatusHistoryRepository;
import com.hmp.sales.feature.order.service.ManagerOrderService;
import com.hmp.sales.feature.notification.event.OrderStatusChangedEvent;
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
import com.hmp.sales.feature.user.entity.User;
import com.hmp.sales.feature.user.repository.UserRepository;
import com.hmp.sales.security.PermissionEvaluationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Triển khai các nghiệp vụ xử lý, tính giá và chuyển trạng thái đơn hàng dành cho Quản lý / Admin.
 */
@Service
@Slf4j
public class ManagerOrderServiceImpl implements ManagerOrderService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository orderStatusHistoryRepository;
    private final UserRepository userRepository;
    private final ProductPriceRepository productPriceRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final CustomerDebtRepository customerDebtRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository productVariantRepository;
    private final ColorRepository colorRepository;
    private final UnitRepository unitRepository;
    private final ProductColorRepository productColorRepository;

    @Autowired(required = false)
    private PermissionEvaluationService permissionEvaluationService;

    /**
     * Constructor tương thích 6 tham số (không kèm repository công nợ).
     */
    public ManagerOrderServiceImpl(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            OrderStatusHistoryRepository orderStatusHistoryRepository,
            UserRepository userRepository,
            ProductPriceRepository productPriceRepository,
            ApplicationEventPublisher eventPublisher) {
        this(orderRepository, orderItemRepository, orderStatusHistoryRepository,
                userRepository, productPriceRepository, eventPublisher, null,
                null, null, null, null, null);
    }

    /**
     * Constructor tương thích 7 tham số.
     */
    public ManagerOrderServiceImpl(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            OrderStatusHistoryRepository orderStatusHistoryRepository,
            UserRepository userRepository,
            ProductPriceRepository productPriceRepository,
            ApplicationEventPublisher eventPublisher,
            CustomerDebtRepository customerDebtRepository) {
        this(orderRepository, orderItemRepository, orderStatusHistoryRepository,
                userRepository, productPriceRepository, eventPublisher, customerDebtRepository,
                null, null, null, null, null);
    }

    /**
     * Khởi tạo ManagerOrderServiceImpl với đầy đủ các phụ thuộc cần thiết.
     */
    @Autowired
    public ManagerOrderServiceImpl(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            OrderStatusHistoryRepository orderStatusHistoryRepository,
            UserRepository userRepository,
            ProductPriceRepository productPriceRepository,
            ApplicationEventPublisher eventPublisher,
            @Autowired(required = false) CustomerDebtRepository customerDebtRepository,
            @Autowired(required = false) ProductRepository productRepository,
            @Autowired(required = false) ProductVariantRepository productVariantRepository,
            @Autowired(required = false) ColorRepository colorRepository,
            @Autowired(required = false) UnitRepository unitRepository,
            @Autowired(required = false) ProductColorRepository productColorRepository) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.orderStatusHistoryRepository = orderStatusHistoryRepository;
        this.userRepository = userRepository;
        this.productPriceRepository = productPriceRepository;
        this.eventPublisher = eventPublisher;
        this.customerDebtRepository = customerDebtRepository;
        this.productRepository = productRepository;
        this.productVariantRepository = productVariantRepository;
        this.colorRepository = colorRepository;
        this.unitRepository = unitRepository;
        this.productColorRepository = productColorRepository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<ManagerOrderSummaryResponse> getAllOrders(ManagerOrderFilterRequest filter, Pageable pageable) {
        if (filter != null) {
            DateUtils.validateDateRange(filter.dateFrom(), filter.dateTo());
        }

        Specification<Order> spec = OrderSpecification.forManager(filter);
        Page<Order> orderPage = orderRepository.findAll(spec, pageable);

        Map<Long, Long> paidAmountByOrderId = Collections.emptyMap();
        if (customerDebtRepository != null && !orderPage.isEmpty()) {
            List<Long> orderIds = orderPage.getContent().stream().map(Order::getId).toList();
            paidAmountByOrderId = customerDebtRepository.findByOrderIdInAndIsDeletedFalse(orderIds)
                    .stream()
                    .collect(Collectors.toMap(
                            debt -> debt.getOrder().getId(),
                            CustomerDebt::getPaidAmount,
                            (first, second) -> first
                    ));
        }

        Map<Long, Long> finalPaidMap = paidAmountByOrderId;
        return PageResponse.from(orderPage.map(order ->
                ManagerOrderSummaryResponse.fromEntity(order, finalPaidMap.get(order.getId()))));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public ManagerOrderStatsResponse getOrderStats(ManagerOrderFilterRequest filter) {
        if (filter != null) {
            DateUtils.validateDateRange(filter.dateFrom(), filter.dateTo());
        }
        Specification<Order> spec = OrderSpecification.forManager(filter);
        return orderRepository.computeManagerOrderStats(spec);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional(readOnly = true)
    public OrderDetailResponse getOrderDetail(Long orderId) {
        Order order = orderRepository.findByIdAndIsDeletedFalse(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng ID: " + orderId));

        return buildOrderDetailResponse(order);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public OrderDetailResponse calculateOrderPrice(Long managerId, Long orderId, CalculateOrderRequest request) {
        Order order = orderRepository.findByIdAndIsDeletedFalse(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng ID: " + orderId));

        if (order.getStatus() == OrderStatus.COMPLETED || order.getStatus() == OrderStatus.CANCELLED) {
            throw new InvalidOrderStateException("Không thể tính giá đơn hàng đang ở trạng thái '" + order.getStatus() + "'.");
        }

        User manager = userRepository.findById(managerId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin quản lý ID: " + managerId));

        List<OrderItem> items = orderItemRepository.findByOrderIdAndIsDeletedFalse(orderId);
        if (items.isEmpty()) {
            throw new BusinessRuleException("Đơn hàng không có sản phẩm nào để tính giá.");
        }

        OrderPriceAuditSnapshot oldPriceSnapshot = OrderPriceAuditSnapshot.from(order, items);

        // Tạo map ghi đè đơn giá và giảm giá theo orderItemId (nếu request truyền vào)
        Map<Long, OrderItemPriceRequest> priceOverrides = Collections.emptyMap();
        if (request != null && request.items() != null && !request.items().isEmpty()) {
            Set<Long> existingItemIds = items.stream().map(OrderItem::getId).collect(Collectors.toSet());
            Set<Long> requestItemIds = new HashSet<>();

            for (OrderItemPriceRequest reqItem : request.items()) {
                if (!existingItemIds.contains(reqItem.orderItemId())) {
                    throw new BusinessRuleException(
                            "Dòng sản phẩm ID: " + reqItem.orderItemId() + " không thuộc đơn hàng ID: " + orderId);
                }
                if (!requestItemIds.add(reqItem.orderItemId())) {
                    throw new BusinessRuleException(
                            "Dòng sản phẩm ID: " + reqItem.orderItemId() + " bị lặp lại trong yêu cầu tính giá.");
                }
            }

            priceOverrides = request.items().stream()
                    .collect(Collectors.toMap(OrderItemPriceRequest::orderItemId, Function.identity(), (first, second) -> second));
        }

        // Tính giá cho từng dòng sản phẩm
        for (OrderItem item : items) {
            OrderItemPriceRequest override = priceOverrides.get(item.getId());

            // 1. Xác định đơn giá áp dụng (Applied Unit Price)
            Integer appliedUnitPrice;
            if (override != null && override.unitPrice() != null) {
                // Quản lý chủ động truyền đơn giá (giảm giá theo đơn giá)
                appliedUnitPrice = override.unitPrice();
            } else if (item.getVariant() != null && item.getUnit() != null) {
                // Tự động tra cứu từ bảng giá niêm yết trong DB
                ProductPrice productPrice = productPriceRepository.findByVariantIdAndUnitId(
                                item.getVariant().getId(), item.getUnit().getId())
                        .orElseThrow(() -> new BusinessRuleException(
                                "Không tìm thấy bảng giá niêm yết cho dòng sản phẩm '" + item.getProductNameSnapshot() + "'. Vui lòng nhập đơn giá thủ công."));
                appliedUnitPrice = productPrice.getPrice();
            } else {
                throw new BusinessRuleException(
                        "Dòng sản phẩm '" + item.getProductNameSnapshot() + "' chưa có bảng giá niêm yết. Vui lòng nhập đơn giá thủ công.");
            }

            // 2. Xác định số tiền giảm giá cho dòng sản phẩm (Item Discount Amount)
            Long itemDiscount = (override != null && override.discountAmount() != null)
                    ? override.discountAmount()
                    : 0L;

            // 3. Tính thành tiền dòng sản phẩm (Gross = UnitPrice * (Size != null ? Size : 1) * Quantity)
            BigDecimal sizeMultiplier = item.getSize() != null ? item.getSize() : BigDecimal.ONE;
            BigDecimal totalUnits = sizeMultiplier.multiply(item.getQuantity());
            BigDecimal grossAmount = BigDecimal.valueOf(appliedUnitPrice).multiply(totalUnits);
            long gross = grossAmount.setScale(0, RoundingMode.HALF_UP).longValue();

            // TotalPrice = max(0, Gross - ItemDiscount)
            long totalPrice = Math.max(0L, gross - itemDiscount);

            if (override != null && override.expectedTotalPrice() != null
                    && !override.expectedTotalPrice().equals(totalPrice)) {
                throw new BusinessRuleException(
                        "Thành tiền dòng sản phẩm '" + item.getProductNameSnapshot()
                                + "' không khớp với dữ liệu gửi lên (kỳ vọng: "
                                + override.expectedTotalPrice() + ", thực tế: " + totalPrice
                                + "). Vui lòng tải lại trang và thử lại.");
            }

            item.setUnitPrice(appliedUnitPrice);
            item.setDiscountAmount(itemDiscount);
            item.setTotalPrice(totalPrice);
        }

        orderItemRepository.saveAll(items);

        // Tính tổng tiền hàng (subtotalAmount)
        long subtotalAmount = items.stream().mapToLong(OrderItem::getTotalPrice).sum();
        if (request != null && request.expectedSubtotalAmount() != null
                && !request.expectedSubtotalAmount().equals(subtotalAmount)) {
            throw new BusinessRuleException(
                    "Tổng tạm tính không khớp với dữ liệu gửi lên (kỳ vọng: "
                            + request.expectedSubtotalAmount() + ", thực tế: " + subtotalAmount
                            + "). Vui lòng tải lại trang và thử lại.");
        }

        // Xác định số tiền giảm giá tổng đơn hàng (Order Discount Amount)
        Long orderDiscount = (request != null && request.discountAmount() != null)
                ? request.discountAmount()
                : 0L;

        // Tính tổng tiền thanh toán cuối cùng: TotalAmount = max(0, SubtotalAmount - OrderDiscount)
        long totalAmount = Math.max(0L, subtotalAmount - orderDiscount);
        if (request != null && request.expectedTotalAmount() != null
                && !request.expectedTotalAmount().equals(totalAmount)) {
            throw new BusinessRuleException(
                    "Tổng thanh toán không khớp với dữ liệu gửi lên (kỳ vọng: "
                            + request.expectedTotalAmount() + ", thực tế: " + totalAmount
                            + "). Vui lòng tải lại trang và thử lại.");
        }

        order.setSubtotalAmount(subtotalAmount);
        order.setDiscountAmount(orderDiscount);
        order.setTotalAmount(totalAmount);
        order.setCalculatedBy(manager);
        order.setCalculatedAt(Instant.now());
        if (request != null && request.note() != null) {
            order.setNoteForDiscount(request.note().trim());
        }

        // LƯU Ý: Thao tác tính giá KHÔNG tự động chuyển trạng thái đơn (giữ nguyên trạng thái hiện tại)
        Order savedOrder = orderRepository.save(order);
        OrderPriceAuditSnapshot newPriceSnapshot = OrderPriceAuditSnapshot.from(savedOrder, items);
        eventPublisher.publishEvent(SystemAuditEvent.withChange(
                managerId, "ORDER_PRICE_CALCULATED", "ORDER", orderId,
                "Quản lý tính giá đơn hàng #" + orderId + " (Tổng tiền: " + totalAmount + ", Giảm giá: " + orderDiscount + ")",
                AuditValueUtils.toJson(oldPriceSnapshot),
                AuditValueUtils.toJson(newPriceSnapshot)));
        log.info("[Order] Quản lý ID={} đã tính giá cho đơn hàng ID={}: Tạm tính={}, Giảm giá đơn={}, Tổng thanh toán={}",
                managerId, orderId, subtotalAmount, orderDiscount, totalAmount);

        return buildOrderDetailResponse(savedOrder);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public OrderDetailResponse confirmOrder(Long managerId, Long orderId) {
        Order order = orderRepository.findByIdAndIsDeletedFalse(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng ID: " + orderId));

        if (order.getStatus() != OrderStatus.PENDING) {
            throw new InvalidOrderStateException("Chỉ có thể xác nhận đơn hàng đang ở trạng thái 'PENDING'. Trạng thái hiện tại: '" + order.getStatus() + "'.");
        }

        if (order.getTotalAmount() == null || order.getCalculatedAt() == null) {
            throw new BusinessRuleException("Đơn hàng chưa được tính giá, không thể xác nhận.");
        }

        User manager = userRepository.findById(managerId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin quản lý ID: " + managerId));

        OrderStatus fromStatus = order.getStatus();
        order.setStatus(OrderStatus.CONFIRMED);
        order.setConfirmedAt(Instant.now());

        Order savedOrder = orderRepository.save(order);

        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(savedOrder)
                .fromStatus(fromStatus)
                .toStatus(OrderStatus.CONFIRMED)
                .changedBy(manager)
                .reason("Quản lý xác nhận giá đơn hàng")
                .createdAt(Instant.now())
                .build();
        orderStatusHistoryRepository.save(history);

        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                savedOrder.getId(),
                savedOrder.getCustomer().getId(),
                fromStatus,
                OrderStatus.CONFIRMED,
                managerId
        ));

        eventPublisher.publishEvent(SystemAuditEvent.withChange(
                managerId, "ORDER_CONFIRMED", "ORDER", orderId,
                "Quản lý xác nhận đơn hàng #" + orderId,
                AuditValueUtils.toJson(new OrderStatusAuditSnapshot(fromStatus.name(), null)),
                AuditValueUtils.toJson(new OrderStatusAuditSnapshot(OrderStatus.CONFIRMED.name(), "Quản lý xác nhận giá đơn hàng"))));

        log.info("[Order] Quản lý ID={} đã xác nhận đơn hàng ID={}", managerId, orderId);

        return buildOrderDetailResponse(savedOrder);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public OrderDetailResponse updateOrderStatus(Long managerId, Long orderId, UpdateOrderStatusRequest request) {
        Order order = orderRepository.findByIdAndIsDeletedFalse(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng ID: " + orderId));

        User manager = userRepository.findById(managerId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin quản lý ID: " + managerId));

        OrderStatus fromStatus = order.getStatus();
        OrderStatus toStatus = request.status();

        validateStatusTransition(order, toStatus);

        order.setStatus(toStatus);
        if (toStatus == OrderStatus.COMPLETED) {
            order.setCompletedAt(Instant.now());
        } else if (toStatus == OrderStatus.CONFIRMED) {
            order.setConfirmedAt(Instant.now());
        }

        Order savedOrder = orderRepository.save(order);

        String reason = request.reason() != null && !request.reason().isBlank()
                ? request.reason().trim()
                : "Quản lý cập nhật trạng thái đơn hàng sang " + toStatus;

        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(savedOrder)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .changedBy(manager)
                .reason(reason)
                .createdAt(Instant.now())
                .build();
        orderStatusHistoryRepository.save(history);

        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                savedOrder.getId(),
                savedOrder.getCustomer().getId(),
                fromStatus,
                toStatus,
                managerId
        ));

        eventPublisher.publishEvent(SystemAuditEvent.withChange(
                managerId, "ORDER_STATUS_UPDATED", "ORDER", orderId,
                "Quản lý chuyển trạng thái đơn hàng #" + orderId + " từ " + fromStatus + " sang " + toStatus,
                AuditValueUtils.toJson(new OrderStatusAuditSnapshot(fromStatus.name(), null)),
                AuditValueUtils.toJson(new OrderStatusAuditSnapshot(toStatus.name(), reason))));

        log.info("[Order] Quản lý ID={} cập nhật trạng thái đơn hàng ID={} từ {} sang {}", managerId, orderId, fromStatus, toStatus);

        return buildOrderDetailResponse(savedOrder);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public OrderDetailResponse cancelOrder(Long managerId, Long orderId, CancelOrderRequest request) {
        Order order = orderRepository.findByIdAndIsDeletedFalse(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng ID: " + orderId));

        // Quản lý được phép hủy đơn ở các trạng thái PENDING, CONFIRMED, PROCESSING, và SHIPPING
        if (order.getStatus() != OrderStatus.PENDING
                && order.getStatus() != OrderStatus.CONFIRMED
                && order.getStatus() != OrderStatus.PROCESSING
                && order.getStatus() != OrderStatus.SHIPPING) {
            throw new InvalidOrderStateException("Không thể hủy đơn hàng đang ở trạng thái '" + order.getStatus() + "'.");
        }

        User manager = userRepository.findById(managerId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin quản lý ID: " + managerId));

        OrderStatus fromStatus = order.getStatus();
        String cancellationReason = (request != null && request.reason() != null && !request.reason().isBlank())
                ? request.reason().trim()
                : null;

        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledBy(manager);
        order.setCancelledAt(Instant.now());
        order.setCancellationReason(cancellationReason);

        Order savedOrder = orderRepository.save(order);

        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(savedOrder)
                .fromStatus(fromStatus)
                .toStatus(OrderStatus.CANCELLED)
                .changedBy(manager)
                .reason(cancellationReason != null ? cancellationReason : "Quản lý hủy đơn hàng")
                .createdAt(Instant.now())
                .build();
        orderStatusHistoryRepository.save(history);

        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                savedOrder.getId(),
                savedOrder.getCustomer().getId(),
                fromStatus,
                OrderStatus.CANCELLED,
                managerId
        ));

        eventPublisher.publishEvent(SystemAuditEvent.withChange(
                managerId, "ORDER_CANCELLED_BY_STAFF", "ORDER", orderId,
                "Quản lý hủy đơn hàng #" + orderId,
                AuditValueUtils.toJson(new OrderStatusAuditSnapshot(fromStatus.name(), null)),
                AuditValueUtils.toJson(new OrderStatusAuditSnapshot(OrderStatus.CANCELLED.name(), cancellationReason))));

        log.info("[Order] Quản lý ID={} đã hủy đơn hàng ID={}", managerId, orderId);

        return buildOrderDetailResponse(savedOrder);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public OrderDetailResponse undoCancelOrder(Long managerId, Long orderId) {
        Order order = orderRepository.findByIdAndIsDeletedFalse(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng ID: " + orderId));

        User manager = userRepository.findById(managerId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin quản lý ID: " + managerId));

        if (order.getStatus() != OrderStatus.CANCELLED) {
            throw new InvalidOrderStateException("Không thể hoàn tác đơn hàng không ở trạng thái CANCELLED. Trạng thái hiện tại: " + order.getStatus());
        }

        // Quy tắc: Nếu khách hàng chủ động hủy thì Quản lý không thể hoàn tác
        if (order.getCancelledBy() != null && order.getCancelledBy().getId().equals(order.getCustomer().getId())) {
            throw new BusinessRuleException("Đơn hàng này do khách hàng chủ động hủy, Quản lý không thể thực hiện hoàn tác.");
        }

        OrderStatusHistory latestCancelHistory = orderStatusHistoryRepository
                .findTopByOrderIdAndToStatusAndIsDeletedFalseOrderByCreatedAtDesc(orderId, OrderStatus.CANCELLED)
                .orElseThrow(() -> new BusinessRuleException("Không tìm thấy lịch sử hủy của đơn hàng, không thể xác định trạng thái hoàn tác."));

        OrderStatus previousStatus = latestCancelHistory.getFromStatus();
        if (previousStatus == null || previousStatus == OrderStatus.CANCELLED) {
            throw new BusinessRuleException("Trạng thái trước khi hủy không hợp lệ để hoàn tác.");
        }

        order.setStatus(previousStatus);
        order.setCancelledBy(null);
        order.setCancelledAt(null);
        order.setCancellationReason(null);
        // Lưu ý: Giữ nguyên confirmedAt cũ, không thay đổi

        Order savedOrder = orderRepository.save(order);

        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(savedOrder)
                .fromStatus(OrderStatus.CANCELLED)
                .toStatus(previousStatus)
                .changedBy(manager)
                .reason("Quản lý hoàn tác hủy đơn hàng")
                .createdAt(Instant.now())
                .build();
        orderStatusHistoryRepository.save(history);

        // Khách hàng nhận được thông báo vì customerId là chủ đơn hàng
        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                savedOrder.getId(),
                savedOrder.getCustomer().getId(),
                OrderStatus.CANCELLED,
                previousStatus,
                managerId
        ));

        eventPublisher.publishEvent(SystemAuditEvent.withChange(
                managerId, "ORDER_CANCEL_UNDONE_BY_STAFF", "ORDER", orderId,
                "Quản lý hoàn tác hủy đơn hàng #" + orderId + ", khôi phục về " + previousStatus,
                AuditValueUtils.toJson(new OrderStatusAuditSnapshot(OrderStatus.CANCELLED.name(), null)),
                AuditValueUtils.toJson(new OrderStatusAuditSnapshot(previousStatus.name(), "Quản lý hoàn tác hủy đơn hàng"))));

        log.info("[Order] Quản lý ID={} hoàn tác hủy thành công đơn hàng ID={}, khôi phục về trạng thái {}",
                managerId, orderId, previousStatus);

        return buildOrderDetailResponse(savedOrder);
    }

    /**
     * Kiểm tra tính hợp lệ của việc chuyển đổi trạng thái đơn hàng theo ma trận vòng đời.
     */
    private void validateStatusTransition(Order order, OrderStatus toStatus) {
        OrderStatus currentStatus = order.getStatus();

        if (currentStatus == OrderStatus.COMPLETED || currentStatus == OrderStatus.CANCELLED) {
            throw new InvalidOrderStateException("Đơn hàng đã ở trạng thái đóng '" + currentStatus + "', không thể chuyển đổi trạng thái.");
        }

        boolean isValid = switch (currentStatus) {
            case PENDING -> {
                if (toStatus == OrderStatus.CONFIRMED) {
                    if (order.getTotalAmount() == null || order.getCalculatedAt() == null) {
                        throw new BusinessRuleException("Đơn hàng chưa được tính giá, không thể chuyển sang trạng thái CONFIRMED.");
                    }
                    yield true;
                }
                yield false;
            }
            case CONFIRMED -> toStatus == OrderStatus.PROCESSING;
            case PROCESSING -> toStatus == OrderStatus.SHIPPING;
            case SHIPPING -> toStatus == OrderStatus.COMPLETED;
            default -> false;
        };

        if (!isValid) {
            throw new InvalidOrderStateException("Không thể chuyển trạng thái đơn hàng từ '" + currentStatus + "' sang '" + toStatus + "'.");
        }
    }

    private OrderDetailResponse buildOrderDetailResponse(Order order) {
        List<OrderItem> items = orderItemRepository.findByOrderIdAndIsDeletedFalse(order.getId());
        List<OrderStatusHistory> history = orderStatusHistoryRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());

        List<OrderItemResponse> itemResponses = items.stream()
                .map(OrderItemResponse::fromEntity)
                .toList();

        List<OrderStatusHistoryResponse> historyResponses = history.stream()
                .map(OrderStatusHistoryResponse::fromEntity)
                .toList();

        return OrderDetailResponse.fromEntity(order, itemResponses, historyResponses);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public OrderDetailResponse createOrderForCustomer(Long actorId, ManagerCreateOrderRequest request) {
        if (permissionEvaluationService != null && !permissionEvaluationService.canPlaceOnlineOrder()) {
            throw new UnauthorizedOperationException("Chức năng đặt hàng trực tuyến hiện đang tạm đóng.");
        }
        User actor = userRepository.findById(actorId)
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin người tạo đơn ID: " + actorId));

        User customer = userRepository.findById(request.customerId())
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin khách hàng ID: " + request.customerId()));

        Order order = Order.builder()
                .customer(customer)
                .createdBy(actor)
                .status(OrderStatus.PENDING)
                .receiverName(request.receiverName().trim())
                .receiverPhone(request.receiverPhone().trim())
                .shippingAddress(request.shippingAddress().trim())
                .deliveryMethod(request.deliveryMethod())
                .note(request.note() != null ? request.note().trim() : null)
                .discountAmount(0L)
                .isDeleted(false)
                .build();

        Order savedOrder = orderRepository.save(order);
        List<OrderItem> savedItems = buildStaffOrderItems(savedOrder, request.items());

        boolean allItemsPriced = savedItems.stream().allMatch(i -> i.getTotalPrice() != null);
        if (allItemsPriced && !savedItems.isEmpty()) {
            long subtotal = savedItems.stream().mapToLong(OrderItem::getTotalPrice).sum();
            savedOrder.setSubtotalAmount(subtotal);
            savedOrder.setTotalAmount(subtotal);
            savedOrder.setCalculatedBy(actor);
            savedOrder.setCalculatedAt(Instant.now());
            savedOrder = orderRepository.save(savedOrder);
        }

        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(savedOrder)
                .fromStatus(null)
                .toStatus(OrderStatus.PENDING)
                .changedBy(actor)
                .reason("Nhân viên tạo đơn hàng hộ khách hàng")
                .createdAt(Instant.now())
                .build();
        OrderStatusHistory savedHistory = orderStatusHistoryRepository.save(history);

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new OrderStatusChangedEvent(
                    savedOrder.getId(), customer.getId(), null, OrderStatus.PENDING, actorId));
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    actorId,
                    "ORDER_CREATED_BY_STAFF",
                    "ORDER",
                    savedOrder.getId(),
                    String.format("Tạo đơn hàng #%d hộ khách hàng %s (ID=%d)",
                            savedOrder.getId(), customer.getEmail(), customer.getId()),
                    null,
                    AuditValueUtils.toJson(Map.of(
                            "orderId", savedOrder.getId(),
                            "customerId", customer.getId(),
                            "createdBy", actorId,
                            "receiverName", savedOrder.getReceiverName(),
                            "receiverPhone", savedOrder.getReceiverPhone()))));
        }

        List<OrderItemResponse> itemResponses = savedItems.stream()
                .map(OrderItemResponse::fromEntity)
                .toList();
        List<OrderStatusHistoryResponse> historyResponses = List.of(OrderStatusHistoryResponse.fromEntity(savedHistory));
        return OrderDetailResponse.fromEntity(savedOrder, itemResponses, historyResponses);
    }

    private List<OrderItem> buildStaffOrderItems(Order order, List<OrderItemRequest> itemRequests) {
        List<OrderItem> itemsToSave = new java.util.ArrayList<>();
        for (OrderItemRequest req : itemRequests) {
            Product product = productRepository.findById(req.productId())
                    .filter(p -> !Boolean.TRUE.equals(p.getIsDeleted()))
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm ID: " + req.productId()));

            if (product.getStatus() != ProductStatus.ACTIVE) {
                throw new BusinessRuleException("Sản phẩm '" + product.getProductName() + "' hiện đang tạm ngừng kinh doanh, không thể đặt hàng.");
            }

            ProductVariant variant = null;
            if (req.variantId() != null) {
                variant = productVariantRepository.findById(req.variantId())
                        .filter(v -> !Boolean.TRUE.equals(v.getIsDeleted()))
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy biến thể sản phẩm ID: " + req.variantId()));
                if (!variant.getProduct().getId().equals(product.getId())) {
                    throw new BusinessRuleException("Biến thể ID " + req.variantId() + " không thuộc sản phẩm '" + product.getProductName() + "'.");
                }
                if (variant.getStatus() != VariantStatus.ACTIVE) {
                    throw new BusinessRuleException("Biến thể sản phẩm '" + variant.getVariantCode() + "' hiện không hoạt động.");
                }
            }

            Color color = null;
            if (req.colorId() != null) {
                color = colorRepository.findByIdAndIsDeletedFalse(req.colorId())
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy màu sắc ID: " + req.colorId()));
                if (color.getStatus() != ColorStatus.ACTIVE) {
                    throw new BusinessRuleException("Màu sắc '" + color.getColorName() + "' hiện đang bị khóa.");
                }
                if (variant == null) {
                    throw new BusinessRuleException("Sản phẩm '" + product.getProductName() + "' chưa chọn biến thể, không thể chọn màu sắc.");
                }
                if (!productColorRepository.existsByVariantIdAndColorId(variant.getId(), color.getId())) {
                    throw new BusinessRuleException("Màu sắc '" + color.getColorName() + "' không thuộc biến thể ID " + variant.getId() + ".");
                }
            }

            Unit unit = null;
            if (req.unitId() != null) {
                unit = unitRepository.findByIdAndIsDeletedFalse(req.unitId())
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn vị tính ID: " + req.unitId()));
                if (unit.getStatus() != UnitStatus.ACTIVE) {
                    throw new BusinessRuleException("Đơn vị tính '" + unit.getUnitName() + "' hiện đang bị khóa.");
                }
                if (variant == null) {
                    throw new BusinessRuleException("Sản phẩm '" + product.getProductName() + "' chưa chọn biến thể, không thể chọn đơn vị tính.");
                }
                if (!productPriceRepository.existsByVariantIdAndUnitId(variant.getId(), unit.getId())) {
                    throw new BusinessRuleException("Đơn vị tính '" + unit.getUnitName() + "' không thuộc biến thể ID " + variant.getId() + ".");
                }
            }

            if (req.quantity() == null || req.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessRuleException("Số lượng đặt hàng phải lớn hơn 0.");
            }
            if (req.size() != null && req.size().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessRuleException("Kích thước (chiều dài) phải lớn hơn 0.");
            }

            Integer unitPrice = null;
            Long totalPrice = null;
            if (variant != null && unit != null) {
                ProductPrice price = productPriceRepository
                        .findByVariantIdAndUnitId(variant.getId(), unit.getId())
                        .orElse(null);
                if (price != null && price.getPrice() != null) {
                    unitPrice = price.getPrice();
                    BigDecimal sizeMultiplier = req.size() != null ? req.size() : BigDecimal.ONE;
                    BigDecimal rawTotal = BigDecimal.valueOf(unitPrice)
                            .multiply(sizeMultiplier)
                            .multiply(req.quantity());
                    totalPrice = rawTotal.setScale(0, RoundingMode.HALF_UP).longValue();
                }
            }

            OrderItem item = OrderItem.builder()
                    .order(order)
                    .product(product)
                    .variant(variant)
                    .unit(unit)
                    .productNameSnapshot(product.getProductName())
                    .variantNameSnapshot(variant != null ? variant.getVariantName() : null)
                    .colorSnapshot(color != null ? color.getColorName() : null)
                    .unitNameSnapshot(unit != null ? unit.getUnitName() : null)
                    .size(req.size())
                    .dimensions(req.dimensions() != null ? req.dimensions().trim() : null)
                    .quantity(req.quantity())
                    .unitPrice(unitPrice)
                    .discountAmount(0L)
                    .totalPrice(totalPrice)
                    .build();
            itemsToSave.add(orderItemRepository.save(item));
        }
        return itemsToSave;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Transactional
    public OrderDetailResponse updateOrderInfo(Long actorId, Long orderId, ManagerUpdateOrderInfoRequest request) {
        Order order = orderRepository.findByIdAndIsDeletedFalse(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng ID: " + orderId));

        if (order.getStatus() == OrderStatus.COMPLETED || order.getStatus() == OrderStatus.CANCELLED) {
            throw new InvalidOrderStateException(
                    "Không thể chỉnh sửa thông tin đơn hàng đang ở trạng thái '" + order.getStatus() + "'.");
        }

        User actor = userRepository.findById(actorId)
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin người thực hiện ID: " + actorId));

        User newCustomer = userRepository.findById(request.customerId())
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin khách hàng ID: " + request.customerId()));

        String newReceiverName = request.receiverName().trim();
        String newReceiverPhone = request.receiverPhone().trim();
        String newShippingAddress = request.shippingAddress().trim();

        Map<String, Object> oldSnapshot = new java.util.LinkedHashMap<>();
        oldSnapshot.put("customerId", order.getCustomer() != null ? order.getCustomer().getId() : null);
        oldSnapshot.put("receiverName", order.getReceiverName());
        oldSnapshot.put("receiverPhone", order.getReceiverPhone());
        oldSnapshot.put("shippingAddress", order.getShippingAddress());

        boolean customerChanged = order.getCustomer() == null || !order.getCustomer().getId().equals(newCustomer.getId());
        if (customerChanged) {
            order.setCustomer(newCustomer);
            if (customerDebtRepository != null) {
                customerDebtRepository.findByOrderIdAndIsDeletedFalse(orderId).ifPresent(debt -> {
                    debt.setCustomer(newCustomer);
                    customerDebtRepository.save(debt);
                });
            }
        }

        if (!newShippingAddress.equals(order.getShippingAddress())) {
            order.setDeliveryLatitude(null);
            order.setDeliveryLongitude(null);
            order.setDeliveryDistanceKm(null);
        }

        order.setReceiverName(newReceiverName);
        order.setReceiverPhone(newReceiverPhone);
        order.setShippingAddress(newShippingAddress);
        Order savedOrder = orderRepository.save(order);

        OrderStatus currentStatus = savedOrder.getStatus();
        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(savedOrder)
                .fromStatus(currentStatus)
                .toStatus(currentStatus)
                .changedBy(actor)
                .reason("Nhân viên cập nhật thông tin đơn hàng")
                .createdAt(Instant.now())
                .build();
        orderStatusHistoryRepository.save(history);

        Map<String, Object> newSnapshot = new java.util.LinkedHashMap<>();
        newSnapshot.put("customerId", newCustomer.getId());
        newSnapshot.put("receiverName", savedOrder.getReceiverName());
        newSnapshot.put("receiverPhone", savedOrder.getReceiverPhone());
        newSnapshot.put("shippingAddress", savedOrder.getShippingAddress());

        if (eventPublisher != null) {
            eventPublisher.publishEvent(SystemAuditEvent.withChange(
                    actorId,
                    "ORDER_INFO_UPDATED_BY_STAFF",
                    "ORDER",
                    savedOrder.getId(),
                    String.format("Nhân viên cập nhật thông tin đơn hàng #%d", savedOrder.getId()),
                    AuditValueUtils.toJson(oldSnapshot),
                    AuditValueUtils.toJson(newSnapshot)));
        }

        return buildOrderDetailResponse(savedOrder);
    }
}

