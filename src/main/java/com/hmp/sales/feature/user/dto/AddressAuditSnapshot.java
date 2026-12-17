package com.hmp.sales.feature.user.dto;

import com.hmp.sales.feature.user.entity.CustomerAddress;

import java.math.BigDecimal;

/**
 * Snapshot DTO lưu trữ thông tin địa chỉ giao nhận hàng dùng cho nhật ký hệ thống
 * ({@code ADDRESS_CREATED}, {@code ADDRESS_UPDATED}, {@code ADDRESS_DELETED}).
 *
 * @param addressLine địa chỉ chi tiết
 * @param province    tỉnh/thành phố
 * @param district    quận/huyện
 * @param ward        phường/xã
 * @param latitude    vĩ độ
 * @param longitude   kinh độ
 * @param isDefault   cờ địa chỉ mặc định
 * @param status      trạng thái địa chỉ
 */
public record AddressAuditSnapshot(
        String addressLine,
        String province,
        String district,
        String ward,
        BigDecimal latitude,
        BigDecimal longitude,
        Boolean isDefault,
        String status
) {

    /**
     * Tạo snapshot từ thực thể {@link CustomerAddress}.
     *
     * @param address thực thể địa chỉ
     * @return {@link AddressAuditSnapshot}
     */
    public static AddressAuditSnapshot fromEntity(CustomerAddress address) {
        if (address == null) {
            return null;
        }
        return new AddressAuditSnapshot(
                address.getAddressLine(),
                address.getProvince(),
                address.getDistrict(),
                address.getWard(),
                address.getLatitude(),
                address.getLongitude(),
                address.getIsDefault(),
                address.getStatus() != null ? address.getStatus().name() : null
        );
    }
}
