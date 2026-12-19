package com.hmp.sales.feature.debt.repository;

import com.hmp.sales.feature.debt.entity.DebtPayment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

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

    /**
     * Tìm một giao dịch thanh toán chưa xóa mềm theo ID thanh toán và ID công nợ cha.
     *
     * @param id     ID giao dịch thanh toán
     * @param debtId ID công nợ cha
     * @return {@link Optional} chứa {@link DebtPayment} nếu tồn tại
     */
    Optional<DebtPayment> findByIdAndDebtIdAndIsDeletedFalse(Long id, Long debtId);
}
