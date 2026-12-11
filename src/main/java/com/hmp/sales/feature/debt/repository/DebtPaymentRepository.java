package com.hmp.sales.feature.debt.repository;

import com.hmp.sales.feature.debt.entity.DebtPayment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository truy vấn bảng {@code debt_payments}.
 */
@Repository
public interface DebtPaymentRepository extends JpaRepository<DebtPayment, Long> {

    /**
     * Lấy toàn bộ lịch sử thanh toán chưa xóa mềm của một công nợ, mới nhất lên đầu.
     *
     * @param debtId ID công nợ
     * @return danh sách {@link DebtPayment}
     */
    List<DebtPayment> findByDebtIdAndIsDeletedFalseOrderByPaymentDateDescIdDesc(Long debtId);
}
