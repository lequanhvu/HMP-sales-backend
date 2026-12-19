package com.hmp.sales.feature.systemlog.repository;

import com.hmp.sales.common.exception.BusinessRuleException;
import com.hmp.sales.common.util.VietnameseStringUtils;
import com.hmp.sales.feature.systemlog.dto.SystemLogSearchRequest;
import com.hmp.sales.feature.systemlog.entity.SystemLog;
import com.hmp.sales.feature.user.entity.RoleCode;
import com.hmp.sales.feature.user.entity.User;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Xây dựng JPA {@link Specification} để tra cứu nhật ký hệ thống theo nhiều tiêu chí.
 */
public final class SystemLogSpecification {

    private static final List<String> CREATE_ACTIONS = List.of(
            "USER_CREATED", "MANAGER_CREATED", "CUSTOMER_REGISTERED",
            "CATEGORY_CREATED", "PRODUCT_CREATED", "VARIANT_ADDED", "PRODUCT_IMAGES_UPLOADED",
            "BRAND_CREATED", "UNIT_CREATED", "COLOR_CREATED",
            "FEATURED_PRODUCT_ADDED", "DEBT_CREATED"
    );

    private static final List<String> UPDATE_ACTIONS = List.of(
            "ROLE_PERMISSIONS_UPDATED", "USER_PHONE_CHANGED", "SYSTEM_SETTING_UPDATED",
            "CATEGORY_UPDATED", "CATEGORY_UNLOCKED",
            "PRODUCT_UPDATED", "PRODUCT_UNLOCKED", "VARIANT_UPDATED", "VARIANT_UNLOCKED",
            "BRAND_UPDATED", "BRAND_UNLOCKED", "UNIT_UPDATED", "UNIT_UNLOCKED",
            "COLOR_UPDATED", "COLOR_UNLOCKED", "FEATURED_PRODUCT_UPDATED",
            "ORDER_PRICE_CALCULATED", "ORDER_CONFIRMED", "ORDER_STATUS_UPDATED",
            "ORDER_CANCEL_UNDONE_BY_STAFF", "DEBT_PAYMENT_RECORDED", "DEBT_PAYMENT_UPDATED"
    );

    private static final List<String> DELETE_ACTIONS = List.of(
            "USER_LOCKED", "USER_SOFT_DELETED",
            "CATEGORY_LOCKED", "CATEGORY_DELETED",
            "PRODUCT_LOCKED", "PRODUCT_DELETED", "PRODUCT_IMAGES_DELETED",
            "VARIANT_LOCKED", "VARIANT_DELETED",
            "BRAND_LOCKED", "BRAND_DELETED", "UNIT_LOCKED", "UNIT_DELETED",
            "COLOR_LOCKED", "COLOR_DELETED", "FEATURED_PRODUCT_DELETED",
            "ORDER_CANCELLED_BY_STAFF"
    );

    private static final List<String> AUTH_ACTIONS = List.of(
            "CUSTOMER_REGISTERED", "LOGIN_BLOCKED_LOCKED_ACCOUNT", "REFRESH_TOKEN_REUSE_DETECTED"
    );

    private SystemLogSpecification() {
        // Lớp tiện ích
    }

    /**
     * Tạo Specification từ bộ lọc tìm kiếm.
     *
     * @param filter bộ lọc tìm kiếm (có thể {@code null})
     * @return Specification cho {@link SystemLog}
     * @throws BusinessRuleException nếu {@code role} không phải mã vai trò hợp lệ
     */
    public static Specification<SystemLog> from(SystemLogSearchRequest filter) {
        RoleCode roleCode = filter != null ? parseRole(filter.role()) : null;
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get("isDeleted")));

            if (filter == null) {
                return cb.and(predicates.toArray(new Predicate[0]));
            }

            if (hasText(filter.activity())) {
                predicates.add(cb.equal(root.get("action"), filter.activity().trim()));
            }
            if (hasText(filter.entityType())) {
                predicates.add(cb.equal(cb.upper(root.get("entityType")),
                        filter.entityType().trim().toUpperCase(Locale.ROOT)));
            }
            if (hasText(filter.status())) {
                predicates.add(cb.equal(cb.upper(root.get("status")),
                        filter.status().trim().toUpperCase(Locale.ROOT)));
            }
            if (hasText(filter.actionGroup())) {
                addActionGroupPredicate(predicates, root.get("action"), filter.actionGroup(), cb);
            }
            if (filter.fromDate() != null) {
                Instant from = filter.fromDate().atStartOfDay().toInstant(ZoneOffset.UTC);
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (filter.toDate() != null) {
                Instant to = filter.toDate().atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC);
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }

            boolean needInnerUser = roleCode != null || filter.actorId() != null || hasText(filter.name())
                    || hasText(filter.phone()) || hasText(filter.email());
            Join<SystemLog, User> userJoin = null;
            if (needInnerUser) {
                userJoin = root.join("user", JoinType.INNER);
                if (filter.actorId() != null) {
                    predicates.add(cb.equal(userJoin.get("id"), filter.actorId()));
                }
                if (roleCode != null) {
                    predicates.add(cb.equal(userJoin.join("role", JoinType.INNER).get("roleCode"), roleCode));
                }
                if (hasText(filter.name())) {
                    String pattern = "%" + VietnameseStringUtils.toUnaccent(filter.name().trim()).toLowerCase(Locale.ROOT) + "%";
                    predicates.add(cb.like(cb.lower(userJoin.get("fullNameUnaccent")), pattern));
                }
                if (hasText(filter.phone())) {
                    predicates.add(cb.like(userJoin.get("phone"), "%" + filter.phone().trim() + "%"));
                }
                if (hasText(filter.email())) {
                    predicates.add(cb.like(cb.lower(userJoin.get("email")),
                            "%" + filter.email().trim().toLowerCase(Locale.ROOT) + "%"));
                }
            }

            if (hasText(filter.keyword())) {
                String rawKw = filter.keyword().trim();
                String lowerKw = "%" + rawKw.toLowerCase(Locale.ROOT) + "%";
                String unaccentKw = "%" + VietnameseStringUtils.toUnaccent(rawKw).toLowerCase(Locale.ROOT) + "%";
                Join<SystemLog, User> leftUser = userJoin != null ? userJoin : root.join("user", JoinType.LEFT);

                List<Predicate> kwPredicates = new ArrayList<>();
                kwPredicates.add(cb.like(cb.lower(root.get("description")), lowerKw));
                kwPredicates.add(cb.like(cb.lower(root.get("entityCode")), lowerKw));
                kwPredicates.add(cb.like(cb.lower(root.get("ipAddress")), lowerKw));
                kwPredicates.add(cb.like(cb.lower(root.get("action")), lowerKw));
                kwPredicates.add(cb.like(cb.lower(leftUser.get("fullNameUnaccent")), unaccentKw));
                kwPredicates.add(cb.like(cb.lower(leftUser.get("email")), lowerKw));

                Long parsedId = tryParsePositiveLong(rawKw.startsWith("#") ? rawKw.substring(1) : rawKw);
                if (parsedId != null) {
                    kwPredicates.add(cb.equal(root.get("id"), parsedId));
                }
                predicates.add(cb.or(kwPredicates.toArray(new Predicate[0])));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static void addActionGroupPredicate(List<Predicate> predicates,
                                                Path<String> actionPath,
                                                String actionGroup,
                                                CriteriaBuilder cb) {
        String group = actionGroup.trim().toUpperCase(Locale.ROOT);
        switch (group) {
            case "CREATE" -> predicates.add(actionPath.in(CREATE_ACTIONS));
            case "UPDATE" -> predicates.add(actionPath.in(UPDATE_ACTIONS));
            case "DELETE" -> predicates.add(actionPath.in(DELETE_ACTIONS));
            case "AUTH" -> predicates.add(actionPath.in(AUTH_ACTIONS));
            case "ALL" -> {
                // Không lọc theo nhóm hành động
            }
            default -> throw new BusinessRuleException("Nhóm hành động không hợp lệ: " + actionGroup);
        }
    }

    private static Long tryParsePositiveLong(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            long val = Long.parseLong(s.trim());
            return val > 0 ? val : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static RoleCode parseRole(String role) {
        if (!hasText(role)) {
            return null;
        }
        String normalized = role.trim().toUpperCase(Locale.ROOT);
        if (normalized.startsWith("ROLE_")) {
            normalized = normalized.substring(5);
        }
        try {
            return RoleCode.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("Vai trò không hợp lệ: " + role);
        }
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
