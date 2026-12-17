package com.hmp.sales.feature.order.dto;

import com.hmp.sales.feature.order.entity.Order;
import com.hmp.sales.feature.order.entity.OrderItem;

import java.util.Collections;
import java.util.List;

/**
 * Snapshot DTO lưu trữ chi tiết giá trị tính giá đơn hàng và từng dòng sản phẩm
 * dùng cho nhật ký hệ thống ({@code ORDER_PRICE_CALCULATED}).
 *
 * @param subtotalAmount  tổng tạm tính trước giảm giá đơn
 * @param discountAmount  số tiền giảm giá toàn đơn
 * @param totalAmount     tổng tiền thanh toán cuối cùng
 * @param noteForDiscount ghi chú giảm giá
 * @param items           danh sách chi tiết giá của từng dòng sản phẩm
 */
public record OrderPriceAuditSnapshot(
        Long subtotalAmount,
        Long discountAmount,
        Long totalAmount,
        String noteForDiscount,
        List<OrderItemPriceAuditSnapshot> items
) {

    /**
     * Snapshot giá của một dòng sản phẩm trong đơn hàng.
     *
     * @param orderItemId    ID dòng sản phẩm
     * @param productName    tên sản phẩm snapshot
     * @param unitPrice      đơn giá áp dụng
     * @param discountAmount số tiền giảm giá dòng
     * @param totalPrice     thành tiền dòng
     */
    public record OrderItemPriceAuditSnapshot(
            Long orderItemId,
            String productName,
            Integer unitPrice,
            Long discountAmount,
            Long totalPrice
    ) {
    }

    /**
     * Tạo snapshot từ thực thể {@link Order} và danh sách {@link OrderItem}.
     *
     * @param order đơn hàng
     * @param items danh sách dòng sản phẩm trong đơn
     * @return {@link OrderPriceAuditSnapshot}
     */
    public static OrderPriceAuditSnapshot from(Order order, List<OrderItem> items) {
        if (order == null) {
            return null;
        }
        List<OrderItemPriceAuditSnapshot> itemSnapshots = items == null
                ? Collections.emptyList()
                : items.stream()
                .map(item -> new OrderItemPriceAuditSnapshot(
                        item.getId(),
                        item.getProductNameSnapshot(),
                        item.getUnitPrice(),
                        item.getDiscountAmount(),
                        item.getTotalPrice()
                ))
                .toList();

        return new OrderPriceAuditSnapshot(
                order.getSubtotalAmount(),
                order.getDiscountAmount(),
                order.getTotalAmount(),
                order.getNoteForDiscount(),
                itemSnapshots
        );
    }
}
