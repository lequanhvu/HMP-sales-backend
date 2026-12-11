package com.hmp.sales.feature.debt.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hmp.sales.feature.debt.entity.DebtPayment;
import com.hmp.sales.feature.debt.entity.PaymentMethod;

import java.time.Instant;

/**
 * Response DTO biểu diễn một lần thanh toán trong lịch sử công nợ.
 *
 * @param paymentId     ID lần thanh toán
 * @param debtId        ID bản ghi công nợ
 * @param amount        số tiền đã thanh toán (VNĐ)
 * @param paymentDate   thời điểm thanh toán
 * @param paymentMethod phương thức thanh toán (CASH / BANK_TRANSFER)
 * @param note          ghi chú thanh toán
 * @param imageEvidence URL ảnh chứng từ thanh toán (nếu có)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DebtPaymentResponse(
        Long paymentId,
        Long debtId,
        Long amount,
        Instant paymentDate,
        PaymentMethod paymentMethod,
        String note,
        String imageEvidence
) {
    /**
     * Chuyển đổi từ entity {@link DebtPayment} sang {@link DebtPaymentResponse}.
     *
     * @param payment entity lịch sử thanh toán
     * @return DTO tương ứng
     */
    public static DebtPaymentResponse fromEntity(DebtPayment payment) {
        if (payment == null) {
            return null;
        }
        return new DebtPaymentResponse(
                payment.getId(),
                payment.getDebt() != null ? payment.getDebt().getId() : null,
                payment.getAmount(),
                payment.getPaymentDate(),
                payment.getPaymentMethod(),
                payment.getNote(),
                payment.getImageEvidence()
        );
    }
}
