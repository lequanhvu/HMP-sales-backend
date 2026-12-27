package com.hmp.sales.feature.info.dto;

import java.time.Instant;

/**
 * DTO phản hồi một mục thông tin doanh nghiệp.
 *
 * @param id          mã định danh mục thông tin
 * @param name        tên mục thông tin
 * @param description mô tả mục thông tin
 * @param updateDate  thời điểm cập nhật gần nhất
 * @param value       giá trị hiển thị
 */
public record CompanyInfoResponse(
        Long id,
        String name,
        String description,
        Instant updateDate,
        String value
) {
}
