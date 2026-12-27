package com.hmp.sales.feature.info.service;

import com.hmp.sales.feature.info.dto.CompanyInfoResponse;

import java.util.List;

/**
 * Dịch vụ quản lý và cung cấp thông tin doanh nghiệp.
 */
public interface CompanyInfoService {

    /**
     * Lấy toàn bộ thông tin doanh nghiệp theo thứ tự id tăng dần.
     *
     * @return danh sách thông tin doanh nghiệp
     */
    List<CompanyInfoResponse> listAll();

    /**
     * Cập nhật giá trị (và mô tả tùy chọn) của một mục thông tin doanh nghiệp.
     *
     * @param actorId     mã người dùng Admin thực hiện cập nhật
     * @param id          mã mục thông tin cần cập nhật
     * @param value       giá trị mới
     * @param description mô tả mới (giữ nguyên nếu null)
     * @return mục thông tin sau khi cập nhật
     */
    CompanyInfoResponse updateInfo(Long actorId, Long id, String value, String description);
}
