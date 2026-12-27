package com.hmp.sales.feature.info.repository;

import com.hmp.sales.feature.info.entity.CompanyInfo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Repository truy vấn thông tin doanh nghiệp từ bảng {@code company_info}.
 */
public interface CompanyInfoRepository extends JpaRepository<CompanyInfo, Long> {

    /**
     * Lấy toàn bộ danh sách thông tin doanh nghiệp theo thứ tự id tăng dần.
     *
     * @return danh sách thông tin doanh nghiệp
     */
    List<CompanyInfo> findAllByOrderByIdAsc();
}
