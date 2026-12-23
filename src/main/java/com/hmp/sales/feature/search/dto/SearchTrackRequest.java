package com.hmp.sales.feature.search.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Yêu cầu ghi nhận hành vi người dùng click chọn sản phẩm từ kết quả hoặc gợi ý tìm kiếm.
 *
 * @param productId ID sản phẩm được click (bắt buộc)
 * @param keyword   từ khóa tìm kiếm liên quan (tùy chọn, tối đa 250 ký tự)
 */
public record SearchTrackRequest(
        @NotNull(message = "ID sản phẩm không được để trống")
        Long productId,

        @Size(max = 250, message = "Từ khóa tìm kiếm không được vượt quá 250 ký tự")
        String keyword
) {
}
