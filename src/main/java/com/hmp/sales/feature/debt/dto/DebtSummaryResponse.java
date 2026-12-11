package com.hmp.sales.feature.debt.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hmp.sales.feature.debt.entity.CustomerDebt;

import java.time.Instant;

/**
 * Response DTO tóm tắt thông tin công nợ cho danh sách phân trang.
 *
 * @param debtId          ID công nợ
 * @param orderId         ID đơn hàng liên kết
 * @param userId          ID khách hàng
 * @param customerName    họ tên khách hàng
 * @param customerPhone   số điện thoại khách hàng
 * @param originalAmount  số tiền nợ gốc ban đầu (VNĐ)
 * @param paidAmount      tổng số tiền đã thanh toán (VNĐ)
 * @param remainingAmount số tiền còn lại chưa thanh toán (VNĐ)
 * @param isCompleted     trạng thái đã tất toán hay chưa
 * @param createdAt       thời điểm tạo công nợ
 * @param updatedAt       thời điểm cập nhật gần nhất
 * @param completeAt      thời điểm tất toán (null nếu chưa tất toán)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DebtSummaryResponse(
        Long debtId,
        Long orderId,
        Long userId,
        String customerName,
        String customerPhone,
        Long originalAmount,
        Long paidAmount,
        Long remainingAmount,
        Boolean isCompleted,
        Instant createdAt,
        Instant updatedAt,
        Instant completeAt
) {
    /**
     * Constructor tương thích ngược 11 tham số (mặc định {@code updatedAt = createdAt}).
     */
    public DebtSummaryResponse(
            Long debtId,
            Long orderId,
            Long userId,
            String customerName,
            String customerPhone,
            Long originalAmount,
            Long paidAmount,
            Long remainingAmount,
            Boolean isCompleted,
            Instant createdAt,
            Instant completeAt
    ) {
        this(debtId, orderId, userId, customerName, customerPhone,
                originalAmount, paidAmount, remainingAmount, isCompleted, createdAt, createdAt, completeAt);
    }

    /**
     * Chuyển đổi từ entity {@link CustomerDebt} sang {@link DebtSummaryResponse}.
     *
     * @param debt entity công nợ
     * @return DTO tóm tắt công nợ
     */
    public static DebtSummaryResponse fromEntity(CustomerDebt debt) {
        if (debt == null) {
            return null;
        }
        return new DebtSummaryResponse(
                debt.getId(),
                debt.getOrder() != null ? debt.getOrder().getId() : null,
                debt.getCustomer() != null ? debt.getCustomer().getId() : null,
                debt.getCustomer() != null ? debt.getCustomer().getFullName() : null,
                debt.getCustomer() != null ? debt.getCustomer().getPhone() : null,
                debt.getOriginalAmount(),
                debt.getPaidAmount(),
                debt.getRemainingAmount(),
                debt.getIsCompleted(),
                debt.getCreatedAt(),
                debt.getUpdatedAt(),
                debt.getCompleteAt()
        );
    }
}
