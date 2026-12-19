package com.hmp.sales.feature.debt.dto;

import com.hmp.sales.feature.debt.entity.CustomerDebt;

/**
 * Snapshot DTO lưu trữ trạng thái công nợ khách hàng và thông tin giao dịch thanh toán (nếu có)
 * dùng cho nhật ký hệ thống ({@code DEBT_CREATED}, {@code DEBT_PAYMENT_RECORDED}, {@code DEBT_PAYMENT_UPDATED}).
 *
 * @param orderId           ID đơn hàng liên kết
 * @param originalAmount    tổng số tiền nợ gốc (VNĐ)
 * @param paidAmount        số tiền đã thanh toán (VNĐ)
 * @param remainingAmount   số tiền còn lại (VNĐ)
 * @param isCompleted       trạng thái đã tất toán
 * @param lastPaymentAmount số tiền thanh toán phát sinh trong thao tác này (nếu có)
 * @param paymentMethod     phương thức thanh toán (nếu có)
 * @param note              ghi chú giao dịch hoặc lý do điều chỉnh (nếu có)
 * @param imageEvidence     URL ảnh chứng từ (nếu có)
 */
public record DebtAuditSnapshot(
        Long orderId,
        Long originalAmount,
        Long paidAmount,
        Long remainingAmount,
        Boolean isCompleted,
        Long lastPaymentAmount,
        String paymentMethod,
        String note,
        String imageEvidence
) {

    /**
     * Tạo snapshot từ thực thể {@link CustomerDebt} không kèm thông tin giao dịch thanh toán mới.
     *
     * @param debt thực thể công nợ
     * @return {@link DebtAuditSnapshot}
     */
    public static DebtAuditSnapshot fromEntity(CustomerDebt debt) {
        return fromEntity(debt, null, null, null, null);
    }

    /**
     * Tạo snapshot từ thực thể {@link CustomerDebt} kèm thông tin giao dịch hoặc ghi chú điều chỉnh.
     *
     * @param debt              thực thể công nợ
     * @param lastPaymentAmount số tiền thanh toán phát sinh
     * @param paymentMethod     phương thức thanh toán
     * @param note              ghi chú
     * @param imageEvidence     URL ảnh chứng từ
     * @return {@link DebtAuditSnapshot}
     */
    public static DebtAuditSnapshot fromEntity(
            CustomerDebt debt,
            Long lastPaymentAmount,
            String paymentMethod,
            String note,
            String imageEvidence
    ) {
        if (debt == null) {
            return null;
        }
        return new DebtAuditSnapshot(
                debt.getOrder() != null ? debt.getOrder().getId() : null,
                debt.getOriginalAmount(),
                debt.getPaidAmount(),
                debt.getRemainingAmount(),
                debt.getIsCompleted(),
                lastPaymentAmount,
                paymentMethod,
                note,
                imageEvidence
        );
    }
}
