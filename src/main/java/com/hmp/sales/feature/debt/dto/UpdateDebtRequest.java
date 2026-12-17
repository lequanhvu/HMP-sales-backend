package com.hmp.sales.feature.debt.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Request DTO để Quản lý / Admin chỉnh sửa số tiền nợ gốc của bản ghi công nợ.
 *
 * @param originalAmount tổng số tiền nợ gốc mới (VNĐ, bắt buộc lớn hơn 0 và không nhỏ hơn số tiền đã trả)
 * @param note           ghi chú lý do điều chỉnh công nợ (tùy chọn, tối đa 500 ký tự)
 */
public record UpdateDebtRequest(
        @NotNull(message = "Số tiền nợ gốc không được để trống.")
        @Positive(message = "Số tiền nợ gốc phải lớn hơn 0.")
        Long originalAmount,

        @Size(max = 500, message = "Ghi chú không được vượt quá 500 ký tự.")
        String note
) {
}
