package com.hmp.sales.feature.debt.repository;

import com.hmp.sales.common.util.VietnameseStringUtils;
import com.hmp.sales.feature.debt.entity.CustomerDebt;
import com.hmp.sales.feature.order.entity.Order;
import com.hmp.sales.feature.user.entity.User;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * Lớp tiện ích xây dựng JPA {@link Specification} cho truy vấn công nợ khách hàng.
 */
public final class CustomerDebtSpecification {

    private CustomerDebtSpecification() {
        // Utility class
    }

    /**
     * Tạo Specification cho Quản lý / Admin lọc danh sách công nợ toàn hệ thống.
     *
     * @param keyword     từ khóa tìm kiếm (tên khách hàng không dấu, SĐT, hoặc mã đơn)
     * @param orderId     lọc chính xác theo mã đơn hàng
     * @param isCompleted lọc theo trạng thái tất toán (true/false)
     * @param updatedFrom lọc theo ngày cập nhật từ (tùy chọn)
     * @param updatedTo   lọc theo ngày cập nhật đến (tùy chọn)
     * @return {@link Specification} cho {@link CustomerDebt}
     */
    public static Specification<CustomerDebt> forManager(
            String keyword,
            Long orderId,
            Boolean isCompleted,
            LocalDate updatedFrom,
            LocalDate updatedTo
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get("isDeleted")));

            if (orderId != null) {
                predicates.add(cb.equal(root.get("order").get("id"), orderId));
            }
            if (isCompleted != null) {
                predicates.add(cb.equal(root.get("isCompleted"), isCompleted));
            }
            if (updatedFrom != null) {
                Instant fromInstant = updatedFrom.atStartOfDay().toInstant(ZoneOffset.UTC);
                predicates.add(cb.greaterThanOrEqualTo(root.get("updatedAt"), fromInstant));
            }
            if (updatedTo != null) {
                Instant toInstant = updatedTo.atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC);
                predicates.add(cb.lessThanOrEqualTo(root.get("updatedAt"), toInstant));
            }

            if (keyword != null && !keyword.isBlank()) {
                String trimmed = keyword.trim();
                String unaccentPattern = "%" + VietnameseStringUtils.toUnaccent(trimmed).toLowerCase() + "%";
                String rawPattern = "%" + trimmed.toLowerCase() + "%";

                Join<CustomerDebt, User> customerJoin = root.join("customer", JoinType.LEFT);
                Join<CustomerDebt, Order> orderJoin = root.join("order", JoinType.LEFT);

                List<Predicate> keywordPredicates = new ArrayList<>();
                keywordPredicates.add(cb.like(cb.lower(customerJoin.get("fullNameUnaccent")), unaccentPattern));
                keywordPredicates.add(cb.like(cb.lower(customerJoin.get("phone")), rawPattern));
                keywordPredicates.add(cb.like(cb.lower(orderJoin.get("receiverPhone")), rawPattern));

                Long parsedOrderId = tryParsePositiveLong(trimmed.replace("#", ""));
                if (parsedOrderId != null) {
                    keywordPredicates.add(cb.equal(orderJoin.get("id"), parsedOrderId));
                }
                predicates.add(cb.or(keywordPredicates.toArray(new Predicate[0])));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * Tạo Specification cho khách hàng xem công nợ của chính mình.
     *
     * @param userId      ID khách hàng đang đăng nhập
     * @param isCompleted lọc theo trạng thái tất toán (tùy chọn)
     * @return {@link Specification} cho {@link CustomerDebt}
     */
    public static Specification<CustomerDebt> forCustomer(Long userId, Boolean isCompleted) {
        return forCustomer(userId, null, isCompleted, null, null);
    }

    /**
     * Tạo Specification cho khách hàng xem và lọc công nợ của chính mình.
     *
     * @param userId      ID khách hàng đang đăng nhập
     * @param orderId     lọc theo mã đơn hàng (tùy chọn)
     * @param isCompleted lọc theo trạng thái tất toán (tùy chọn)
     * @param updatedFrom lọc theo ngày cập nhật từ (tùy chọn)
     * @param updatedTo   lọc theo ngày cập nhật đến (tùy chọn)
     * @return {@link Specification} cho {@link CustomerDebt}
     */
    public static Specification<CustomerDebt> forCustomer(
            Long userId,
            Long orderId,
            Boolean isCompleted,
            LocalDate updatedFrom,
            LocalDate updatedTo
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get("isDeleted")));
            predicates.add(cb.equal(root.get("customer").get("id"), userId));

            if (orderId != null) {
                predicates.add(cb.equal(root.get("order").get("id"), orderId));
            }
            if (isCompleted != null) {
                predicates.add(cb.equal(root.get("isCompleted"), isCompleted));
            }
            if (updatedFrom != null) {
                Instant fromInstant = updatedFrom.atStartOfDay().toInstant(ZoneOffset.UTC);
                predicates.add(cb.greaterThanOrEqualTo(root.get("updatedAt"), fromInstant));
            }
            if (updatedTo != null) {
                Instant toInstant = updatedTo.atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC);
                predicates.add(cb.lessThanOrEqualTo(root.get("updatedAt"), toInstant));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static Long tryParsePositiveLong(String value) {
        try {
            long parsed = Long.parseLong(value);
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
