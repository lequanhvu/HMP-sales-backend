package com.hmp.sales.feature.product.service.impl;

import java.util.UUID;

/**
 * Tiện ích nội bộ dùng chung cho các dịch vụ danh mục sản phẩm (Màu sắc, Thương hiệu, Đơn vị tính).
 */
final class MasterDataUtils {

    private MasterDataUtils() {
        throw new UnsupportedOperationException("Lớp tiện ích không thể khởi tạo instance.");
    }

    /**
     * Nối thêm hậu tố UUID vào sau tên bản ghi khi xóa mềm để giải phóng ràng buộc UNIQUE,
     * đồng thời bảo đảm tổng độ dài không vượt quá giới hạn cột trong cơ sở dữ liệu.
     *
     * @param originalName tên gốc trước khi xóa
     * @param maxLength    độ dài tối đa của cột tên trong DB
     * @return tên mới đã gắn hậu tố UUID
     */
    static String appendDeletedUuid(String originalName, int maxLength) {
        String suffix = "_" + UUID.randomUUID();
        String base = originalName != null ? originalName : "";
        int maxPrefixLength = Math.max(0, maxLength - suffix.length());
        String prefix = base.length() > maxPrefixLength ? base.substring(0, maxPrefixLength) : base;
        String combined = prefix + suffix;
        return combined.length() > maxLength ? combined.substring(0, maxLength) : combined;
    }
}
