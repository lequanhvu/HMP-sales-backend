package com.hmp.sales.feature.order.dto;

import com.hmp.sales.feature.order.entity.DeliveryMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * DTO yêu cầu tạo đơn hàng hộ khách hàng dành cho Admin / Quản lý.
 *
 * @param customerId      ID khách hàng chủ đơn hàng
 * @param receiverName    họ tên người nhận hàng
 * @param receiverPhone   số điện thoại người nhận hàng
 * @param shippingAddress địa chỉ nhận hàng cụ thể
 * @param deliveryMethod  hình thức nhận hàng (SHIPPING hoặc PICKUP)
 * @param note            ghi chú đơn hàng (tùy chọn)
 * @param items           danh sách sản phẩm đặt mua
 */
public record ManagerCreateOrderRequest(
        @NotNull(message = "Vui lòng chọn khách hàng")
        @Positive(message = "Mã khách hàng không hợp lệ")
        Long customerId,

        @NotBlank(message = "Tên người nhận không được để trống")
        @Size(max = 150, message = "Tên người nhận không được vượt quá 150 ký tự")
        String receiverName,

        @NotBlank(message = "Số điện thoại người nhận không được để trống")
        @Pattern(regexp = "^(0|\\+84)[0-9]{9,10}$", message = "Số điện thoại người nhận không đúng định dạng")
        String receiverPhone,

        @NotBlank(message = "Địa chỉ nhận hàng không được để trống")
        @Size(max = 1000, message = "Địa chỉ nhận hàng không được vượt quá 1000 ký tự")
        String shippingAddress,

        DeliveryMethod deliveryMethod,

        @Size(max = 1000, message = "Ghi chú không được vượt quá 1000 ký tự")
        String note,

        @NotEmpty(message = "Đơn hàng phải chứa ít nhất một sản phẩm")
        List<@Valid OrderItemRequest> items
) {
    public ManagerCreateOrderRequest {
        if (deliveryMethod == null) {
            deliveryMethod = DeliveryMethod.SHIPPING;
        }
    }
}
