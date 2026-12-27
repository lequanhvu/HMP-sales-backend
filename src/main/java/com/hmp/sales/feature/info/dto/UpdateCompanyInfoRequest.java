package com.hmp.sales.feature.info.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload cập nhật một mục thông tin doanh nghiệp.
 *
 * @param value       giá trị mới (bắt buộc, không được để trống)
 * @param description mô tả mới (tùy chọn; giữ nguyên nếu null)
 */
public record UpdateCompanyInfoRequest(
        @NotBlank(message = "Giá trị thông tin không được để trống")
        @Size(max = 1000, message = "Giá trị thông tin tối đa 1000 ký tự")
        String value,

        @Size(max = 500, message = "Mô tả tối đa 500 ký tự")
        String description
) {
}
