package com.hmp.sales.feature.delivery.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * DTO phản hồi tọa độ định vị địa chỉ từ Goong Place Detail hoặc Forward Geocode.
 *
 * @param placeId       mã định danh địa điểm trên Goong (nếu có)
 * @param address       địa chỉ chuẩn hóa tìm được trên bản đồ
 * @param lat           vĩ độ (latitude)
 * @param lng           kinh độ (longitude)
 * @param fallbackLevel cấp độ định vị: {@code NONE} (khớp chi tiết), {@code WARD} (lùi về tâm Xã/Thị trấn),
 *                      {@code DISTRICT} (lùi về tâm Huyện)
 * @param landmarkHint  ghi chú thôn/xóm gốc của khách hàng khi hệ thống phải fallback về cấp Xã/Huyện
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GoongLocationResponse(
        String placeId,
        String address,
        double lat,
        double lng,
        String fallbackLevel,
        String landmarkHint
) {
    /**
     * Kiểm tra kết quả có phải là định vị lùi cấp hành chính (fallback) hay không.
     *
     * @return {@code true} nếu đã lùi về tâm Xã hoặc Huyện
     */
    public boolean isFallback() {
        return fallbackLevel != null && !"NONE".equalsIgnoreCase(fallbackLevel);
    }
}
