package com.hmp.sales.feature.debt.repository;

import com.hmp.sales.feature.debt.dto.DebtStatsResponse;
import com.hmp.sales.feature.debt.entity.CustomerDebt;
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
 * Triển khai truy vấn tổng hợp thống kê công nợ bằng JPA Criteria API.
 */
@Repository
public class CustomerDebtRepositoryImpl implements CustomerDebtRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * {@inheritDoc}
     */
    @Override
    public DebtStatsResponse computeStats(Specification<CustomerDebt> spec) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<CustomerDebt> root = query.from(CustomerDebt.class);

        Expression<Long> totalCount = cb.count(root);
        Expression<Long> pendingCount = cb.sum(
                cb.<Long>selectCase()
                        .when(cb.isFalse(root.get("isCompleted")), 1L)
                        .otherwise(0L)
        );
        Expression<Long> completedCount = cb.sum(
                cb.<Long>selectCase()
                        .when(cb.isTrue(root.get("isCompleted")), 1L)
                        .otherwise(0L)
        );
        Expression<Long> remainingSum = cb.sum(root.get("remainingAmount"));

        query.multiselect(totalCount, pendingCount, completedCount, remainingSum);
        if (spec != null) {
            Predicate predicate = spec.toPredicate(root, query, cb);
            if (predicate != null) {
                query.where(predicate);
            }
        }

        Tuple tuple = entityManager.createQuery(query).getSingleResult();
        long total = toLong(tuple.get(0));
        long pending = toLong(tuple.get(1));
        long completed = toLong(tuple.get(2));
        long remaining = toLong(tuple.get(3));
        return new DebtStatsResponse(total, pending, completed, remaining);
    }

    private long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }
}
