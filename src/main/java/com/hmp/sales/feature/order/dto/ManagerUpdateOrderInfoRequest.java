package com.hmp.sales.feature.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * DTO yêu cầu cập nhật thông tin đơn hàng (khách hàng, người nhận, số điện thoại, địa chỉ)
 * dành cho Quản lý (Manager) và Admin.
 * <p>
 * Được phép thực hiện ở mọi trạng thái đơn hàng ngoại trừ {@code COMPLETED} và {@code CANCELLED}.
 * </p>
 *
 * @param customerId      ID khách hàng chủ đơn hàng
 * @param receiverName    họ và tên người nhận hàng
 * @param receiverPhone   số điện thoại người nhận hàng
 * @param shippingAddress địa chỉ nhận hàng chi tiết
 */
public record ManagerUpdateOrderInfoRequest(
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
        String shippingAddress
) {
}
