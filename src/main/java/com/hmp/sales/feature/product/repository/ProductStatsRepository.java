package com.hmp.sales.feature.product.repository;

import com.hmp.sales.feature.product.entity.ProductStats;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/**
 * Repository truy vấn thống kê độ phổ biến đặt mua của sản phẩm.
 */
public interface ProductStatsRepository extends JpaRepository<ProductStats, Long> {

    /**
     * Lấy danh sách ID sản phẩm ACTIVE có lượt đặt mua > 0, sắp xếp theo số đơn giảm dần.
     *
     * @return danh sách productId phổ biến nhất
     */
    @Query("""
            SELECT ps.productId FROM ProductStats ps
            JOIN ps.product p
            WHERE ps.orderCount > 0
              AND p.isDeleted = false
              AND p.status = 'ACTIVE'
            ORDER BY ps.orderCount DESC, ps.lastOrderedAt DESC, ps.productId ASC
            """)
    List<Long> findMostOrderedActiveProductIds();
}
