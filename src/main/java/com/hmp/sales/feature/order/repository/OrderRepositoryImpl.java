package com.hmp.sales.feature.order.repository;

import com.hmp.sales.feature.order.dto.ManagerOrderStatsResponse;
import com.hmp.sales.feature.order.entity.Order;
import com.hmp.sales.feature.order.entity.OrderStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

/**
 * Triển khai truy vấn thống kê đơn hàng bằng JPA Criteria API.
 */
@Repository
public class OrderRepositoryImpl implements OrderRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * {@inheritDoc}
     */
    @Override
    public ManagerOrderStatsResponse computeManagerOrderStats(Specification<Order> spec) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Order> root = query.from(Order.class);

        Expression<Long> totalCount = cb.count(root);
        Expression<Long> pendingCount = cb.sum(
                cb.<Long>selectCase()
                        .when(cb.equal(root.get("status"), OrderStatus.PENDING), 1L)
                        .otherwise(0L)
        );
        Expression<Long> completedCount = cb.sum(
                cb.<Long>selectCase()
                        .when(cb.equal(root.get("status"), OrderStatus.COMPLETED), 1L)
                        .otherwise(0L)
        );
        Expression<Long> amountSum = cb.sum(
                cb.<Long>selectCase()
                        .when(
                                cb.notEqual(root.get("status"), OrderStatus.CANCELLED),
                                cb.coalesce(root.get("totalAmount"), 0L)
                        )
                        .otherwise(0L)
        );

        query.multiselect(totalCount, pendingCount, completedCount, amountSum);
        if (spec != null) {
            Predicate predicate = spec.toPredicate(root, query, cb);
            if (predicate != null) {
                query.where(predicate);
            }
        }

        Tuple tuple = entityManager.createQuery(query).getSingleResult();
        return new ManagerOrderStatsResponse(
                toLong(tuple.get(0)),
                toLong(tuple.get(1)),
                toLong(tuple.get(2)),
                toLong(tuple.get(3))
        );
    }

    private long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }
}
