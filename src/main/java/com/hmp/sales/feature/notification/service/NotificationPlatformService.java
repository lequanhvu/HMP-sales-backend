package com.hmp.sales.feature.notification.service;

import com.hmp.sales.feature.notification.dto.NotificationPlatformResponse;
import com.hmp.sales.feature.notification.dto.NotificationPlatformUpdateRequest;

import java.util.List;

/**
 * Service quản lý cấu hình các nền tảng gửi thông báo (SMS, ZALO, EMAIL).
 */
public interface NotificationPlatformService {

    /**
     * Lấy danh sách tất cả nền tảng thông báo.
     *
     * @return danh sách {@link NotificationPlatformResponse}
     */
    List<NotificationPlatformResponse> listPlatforms();

    /**
     * Cập nhật trạng thái bật/tắt (hoặc tên/mô tả) của một nền tảng thông báo.
     *
     * @param code    mã nền tảng (SMS, ZALO, EMAIL)
     * @param request dữ liệu cập nhật
     * @param actorId ID Admin thực hiện thao tác
     * @return thông tin nền tảng sau khi cập nhật
     */
    NotificationPlatformResponse updatePlatform(String code, NotificationPlatformUpdateRequest request, Long actorId);

    /**
     * Kiểm tra một nền tảng thông báo có đang được bật hay không.
     *
     * @param code mã nền tảng (SMS, ZALO, EMAIL)
     * @return true nếu đang bật, false nếu tắt hoặc không tồn tại
     */
    boolean isPlatformEnabled(String code);
}
