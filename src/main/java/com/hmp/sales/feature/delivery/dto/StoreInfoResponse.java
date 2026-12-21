package com.hmp.sales.feature.delivery.dto;

import java.math.BigDecimal;

/**
 * DTO phản hồi thông tin vị trí và bán kính phục vụ của xưởng cho bản đồ Frontend.
 *
 * @param storeName        tên xưởng sản xuất
 * @param storeAddress     địa chỉ xưởng sản xuất
 * @param storeLatitude    vĩ độ tâm xưởng
 * @param storeLongitude   kinh độ tâm xưởng
 * @param maxRadiusKm      bán kính giao hàng tối đa cho phép (km)
 * @param storeHotline     số điện thoại hotline liên hệ
 * @param goongMaptilesKey khóa MapTiles của Goong dùng khởi tạo bản đồ Vector phía trình duyệt
 */
public record StoreInfoResponse(
        String storeName,
        String storeAddress,
        BigDecimal storeLatitude,
        BigDecimal storeLongitude,
        BigDecimal maxRadiusKm,
        String storeHotline,
        String goongMaptilesKey
) {
    /**
     * Constructor tương thích ngược không truyền khóa MapTiles.
     *
     * @param storeName      tên xưởng sản xuất
     * @param storeAddress   địa chỉ xưởng sản xuất
     * @param storeLatitude  vĩ độ tâm xưởng
     * @param storeLongitude kinh độ tâm xưởng
     * @param maxRadiusKm    bán kính giao hàng tối đa (km)
     * @param storeHotline   số điện thoại hotline
     */
    public StoreInfoResponse(
            String storeName,
            String storeAddress,
            BigDecimal storeLatitude,
            BigDecimal storeLongitude,
            BigDecimal maxRadiusKm,
            String storeHotline
    ) {
        this(storeName, storeAddress, storeLatitude, storeLongitude, maxRadiusKm, storeHotline, "");
    }
}
