package com.hmp.sales.feature.order.repository;

import com.hmp.sales.feature.order.dto.ManagerOrderStatsResponse;
import com.hmp.sales.feature.order.entity.Order;
import org.springframework.data.jpa.domain.Specification;

/**
 * Repository mở rộng phục vụ truy vấn thống kê đơn hàng theo {@link Specification}.
 */
public interface OrderRepositoryCustom {

    /**
     * Tính toán thống kê tổng hợp đơn hàng trên tập bản ghi thỏa mãn {@code spec}.
     *
     * @param spec điều kiện lọc đơn hàng
     * @return {@link ManagerOrderStatsResponse} chứa số lượng và tổng tiền (không gồm đơn hủy)
     */
    ManagerOrderStatsResponse computeManagerOrderStats(Specification<Order> spec);
}
