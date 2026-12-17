package com.hmp.sales.feature.order.dto;

/**
 * Snapshot DTO lưu trữ trạng thái và lý do thay đổi trạng thái đơn hàng dùng cho nhật ký hệ thống.
 *
 * @param status mã trạng thái đơn hàng
 * @param reason lý do chuyển trạng thái hoặc hủy đơn (tùy chọn)
 */
public record OrderStatusAuditSnapshot(
        String status,
        String reason
) {
}
