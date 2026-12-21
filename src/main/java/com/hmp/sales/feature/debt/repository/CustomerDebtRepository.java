package com.hmp.sales.feature.debt.repository;

import com.hmp.sales.feature.debt.entity.CustomerDebt;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Repository truy vấn bảng {@code customer_debts}.
 */
@Repository
public interface CustomerDebtRepository extends
        JpaRepository<CustomerDebt, Long>,
        JpaSpecificationExecutor<CustomerDebt>,
        CustomerDebtRepositoryCustom {

    /**
     * Kiểm tra đơn hàng đã có bản ghi công nợ chưa bị xóa mềm hay chưa.
     *
     * @param orderId ID đơn hàng
     * @return true nếu đã tồn tại
     */
    boolean existsByOrderIdAndIsDeletedFalse(Long orderId);

    /**
     * Tìm bản ghi công nợ theo ID kèm thông tin khách hàng và đơn hàng.
     *
     * @param debtId ID công nợ
     * @return Optional chứa {@link CustomerDebt}
     */
    @EntityGraph(attributePaths = {"customer", "order"})
    Optional<CustomerDebt> findByIdAndIsDeletedFalse(Long debtId);

    /**
     * Tìm bản ghi công nợ theo ID đơn hàng kèm thông tin khách hàng và đơn hàng.
     *
     * @param orderId ID đơn hàng
     * @return Optional chứa {@link CustomerDebt}
     */
    @EntityGraph(attributePaths = {"customer", "order"})
    Optional<CustomerDebt> findByOrderIdAndIsDeletedFalse(Long orderId);

    /**
     * Lấy danh sách công nợ theo tập hợp ID đơn hàng (tránh N+1 khi render bảng đơn hàng).
     *
     * @param orderIds tập hợp ID đơn hàng
     * @return danh sách {@link CustomerDebt} tương ứng
     */
    @Query("SELECT d FROM CustomerDebt d JOIN FETCH d.order WHERE d.order.id IN :orderIds AND d.isDeleted = false")
    List<CustomerDebt> findByOrderIdInAndIsDeletedFalse(@Param("orderIds") Collection<Long> orderIds);

    /**
     * Đếm số công nợ chưa tất toán được tạo trong khoảng thời gian [start, end).
     *
     * @param start mốc bắt đầu (inclusive)
     * @param end   mốc kết thúc (exclusive)
     * @return số lượng công nợ chưa tất toán
     */
    long countByIsCompletedFalseAndIsDeletedFalseAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            Instant start, Instant end);
}
