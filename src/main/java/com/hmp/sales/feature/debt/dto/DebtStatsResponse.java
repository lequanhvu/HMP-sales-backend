package com.hmp.sales.feature.debt.dto;

/**
 * DTO thống kê tổng hợp công nợ theo bộ lọc hiện tại.
 *
 * @param totalDebts           tổng số hồ sơ công nợ khớp bộ lọc
 * @param pendingDebts         số hồ sơ công nợ chưa tất toán khớp bộ lọc
 * @param completedDebts       số hồ sơ công nợ đã tất toán khớp bộ lọc
 * @param totalRemainingAmount tổng số tiền còn cần phải tất toán (VND)
 */
public record DebtStatsResponse(
        long totalDebts,
        long pendingDebts,
        long completedDebts,
        long totalRemainingAmount
) {
}
