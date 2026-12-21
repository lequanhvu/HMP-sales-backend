package com.hmp.sales.feature.debt.repository;

import com.hmp.sales.feature.debt.dto.DebtStatsResponse;
import com.hmp.sales.feature.debt.entity.CustomerDebt;
import org.springframework.data.jpa.domain.Specification;

/**
 * Repository mở rộng phục vụ truy vấn tổng hợp thống kê công nợ theo {@link Specification}.
 */
public interface CustomerDebtRepositoryCustom {

    /**
     * Tính toán thống kê tổng hợp công nợ trên tập bản ghi thỏa mãn {@code spec}.
     *
     * @param spec điều kiện lọc công nợ
     * @return {@link DebtStatsResponse} chứa số lượng và tổng tiền cần tất toán
     */
    DebtStatsResponse computeStats(Specification<CustomerDebt> spec);
}
