package com.hmp.sales.feature.debt.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.hmp.sales.feature.debt.entity.CustomerDebt;

import java.time.Instant;
import java.util.List;

/**
 * Response DTO chi tiết công nợ kèm danh sách lịch sử thanh toán.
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
 * @param payments        danh sách lịch sử thanh toán sắp xếp mới nhất trước
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DebtDetailResponse(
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
        Instant completeAt,
        List<DebtPaymentResponse> payments
) {
    /**
     * Chuyển đổi từ entity {@link CustomerDebt} và danh sách {@link DebtPaymentResponse}.
     *
     * @param debt     entity công nợ
     * @param payments danh sách lịch sử thanh toán
     * @return DTO chi tiết công nợ
     */
    public static DebtDetailResponse fromEntity(CustomerDebt debt, List<DebtPaymentResponse> payments) {
        if (debt == null) {
            return null;
        }
        return new DebtDetailResponse(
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
                debt.getCompleteAt(),
                payments
        );
    }
}
