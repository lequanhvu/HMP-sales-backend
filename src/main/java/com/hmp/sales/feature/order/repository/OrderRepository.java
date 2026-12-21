package com.hmp.sales.feature.order.repository;

import com.hmp.sales.feature.order.entity.Order;
import com.hmp.sales.feature.order.entity.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Repository truy xuất dữ liệu Đơn hàng (Order).
 */
@Repository
public interface OrderRepository extends
        JpaRepository<Order, Long>,
        JpaSpecificationExecutor<Order>,
        OrderRepositoryCustom {

    /**
     * Tìm đơn hàng theo ID và chưa xóa mềm.
     *
     * @param id ID đơn hàng
     * @return Optional chứa đơn hàng
     */
    Optional<Order> findByIdAndIsDeletedFalse(Long id);

    /**
     * Tìm đơn hàng theo ID, thuộc về một khách hàng cụ thể và chưa xóa mềm.
     *
     * @param id         ID đơn hàng
     * @param customerId ID khách hàng
     * @return Optional chứa đơn hàng
     */
    Optional<Order> findByIdAndCustomerIdAndIsDeletedFalse(Long id, Long customerId);

    /**
     * Lấy danh sách đơn hàng của một khách hàng có phân trang, sắp xếp mới nhất trước.
     *
     * @param customerId ID khách hàng
     * @param pageable   thông tin phân trang
     * @return trang đơn hàng chưa bị xóa mềm
     */
    Page<Order> findByCustomerIdAndIsDeletedFalseOrderByCreatedAtDesc(Long customerId, Pageable pageable);

    /**
     * Tìm các đơn hàng có trạng thái cụ thể và thời điểm xác nhận giá trước một mốc thời gian.
     * <p>
     * Dùng cho tác vụ nền (Scheduler) tự động chuyển đơn hàng từ {@code CONFIRMED}
     * sang {@code PROCESSING} khi hết thời hạn hủy.
     * </p>
     *
     * @param status     trạng thái đơn hàng (ví dụ: CONFIRMED)
     * @param cutoffTime mốc thời gian hết hạn (thời điểm hiện tại trừ đi cancellationWindowMinutes)
     * @return danh sách các đơn hàng thỏa mãn điều kiện
     */
    List<Order> findByStatusAndConfirmedAtBeforeAndIsDeletedFalse(OrderStatus status, Instant cutoffTime);

    /**
     * Đếm số lượng đơn hàng chưa bị xóa mềm được tạo trong khoảng [start, end).
     *
     * @param start mốc bắt đầu (inclusive)
     * @param end   mốc kết thúc (exclusive)
     * @return số lượng đơn hàng
     */
    long countByIsDeletedFalseAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant start, Instant end);

    /**
     * Lấy danh sách thời điểm tạo của các đơn hàng chưa xóa mềm trong khoảng [start, end).
     *
     * @param start mốc bắt đầu (inclusive)
     * @param end   mốc kết thúc (exclusive)
     * @return danh sách thời điểm tạo đơn
     */
    @Query("SELECT o.createdAt FROM Order o WHERE o.isDeleted = false AND o.createdAt >= :start AND o.createdAt < :end")
    List<Instant> findCreatedAtBetween(@Param("start") Instant start, @Param("end") Instant end);

    /**
     * Thống kê số lượng đơn hàng theo từng trạng thái trong khoảng [start, end).
     *
     * @param start mốc bắt đầu (inclusive)
     * @param end   mốc kết thúc (exclusive)
     * @return danh sách cặp [OrderStatus, Long]
     */
    @Query("SELECT o.status, COUNT(o) FROM Order o WHERE o.isDeleted = false AND o.createdAt >= :start AND o.createdAt < :end GROUP BY o.status")
    List<Object[]> countByStatusBetween(@Param("start") Instant start, @Param("end") Instant end);
}

