package com.hmp.sales.feature.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * DTO yêu cầu cập nhật thông tin nhận hàng của đơn hàng từ phía Khách hàng.
 * <p>
 * Khách hàng chỉ được phép cập nhật tên người nhận, số điện thoại người nhận và địa chỉ nhận hàng
 * (thông qua {@code addressId} từ sổ địa chỉ) khi đơn hàng đang ở trạng thái {@code PENDING}.
 * </p>
 *
 * @param receiverName  họ và tên người nhận hàng mới
 * @param receiverPhone số điện thoại người nhận hàng mới
 * @param addressId     mã ID địa chỉ nhận hàng mới trong sổ địa chỉ (tùy chọn; {@code null} nếu giữ nguyên địa chỉ cũ)
 */
public record UpdateOrderDeliveryInfoRequest(
        @NotBlank(message = "Tên người nhận không được để trống")
        @Size(max = 150, message = "Tên người nhận không được vượt quá 150 ký tự")
        String receiverName,

        @NotBlank(message = "Số điện thoại người nhận không được để trống")
        @Pattern(regexp = "^(0|\\+84)[0-9]{9,10}$", message = "Số điện thoại không đúng định dạng")
        String receiverPhone,

        @Positive(message = "Mã địa chỉ nhận hàng không hợp lệ")
        Long addressId
) {
}
