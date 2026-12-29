package com.hmp.sales.feature.info.dto;

/**
 * DTO phản hồi trạng thái các tính năng công khai của hệ thống cho khách vãng lai.
 *
 * @param onlineOrderingEnabled cờ cho biết vai trò CUSTOMER có đang được bật quyền đặt hàng trực tuyến hay không
 */
public record PublicFeaturesResponse(
        boolean onlineOrderingEnabled
) {
}
