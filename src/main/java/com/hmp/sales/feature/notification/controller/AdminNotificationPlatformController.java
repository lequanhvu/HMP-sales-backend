package com.hmp.sales.feature.notification.controller;

import com.hmp.sales.common.response.ApiSuccessResponse;
import com.hmp.sales.common.util.SecurityUtils;
import com.hmp.sales.feature.notification.dto.NotificationPlatformResponse;
import com.hmp.sales.feature.notification.dto.NotificationPlatformUpdateRequest;
import com.hmp.sales.feature.notification.service.NotificationPlatformService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST Controller quản trị cấu hình các kênh thông báo (SMS, ZALO, EMAIL) dành riêng cho Admin.
 */
@RestController
@RequestMapping("/api/v1/admin/notification-platforms")
public class AdminNotificationPlatformController {

    private final NotificationPlatformService platformService;

    /**
     * Khởi tạo controller với {@link NotificationPlatformService}.
     *
     * @param platformService service quản lý cấu hình nền tảng thông báo
     */
    public AdminNotificationPlatformController(NotificationPlatformService platformService) {
        this.platformService = platformService;
    }

    /**
     * Lấy danh sách toàn bộ nền tảng thông báo.
     *
     * @return danh sách {@link NotificationPlatformResponse}
     */
    @GetMapping
    public ResponseEntity<ApiSuccessResponse<List<NotificationPlatformResponse>>> listPlatforms() {
        return ResponseEntity.ok(ApiSuccessResponse.success(platformService.listPlatforms()));
    }

    /**
     * Cập nhật trạng thái bật/tắt hoặc thông tin nền tảng thông báo theo mã code.
     *
     * @param code    mã nền tảng (SMS, ZALO, EMAIL)
     * @param request dữ liệu cập nhật
     * @param jwt     JWT của Admin đang thao tác
     * @return thông tin nền tảng sau khi cập nhật
     */
    @PatchMapping("/{code}")
    public ResponseEntity<ApiSuccessResponse<NotificationPlatformResponse>> updatePlatform(
            @PathVariable String code,
            @Valid @RequestBody NotificationPlatformUpdateRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        Long actorId = SecurityUtils.extractUserId(jwt);
        NotificationPlatformResponse response = platformService.updatePlatform(code, request, actorId);
        return ResponseEntity.ok(ApiSuccessResponse.success("Cập nhật kênh thông báo thành công.", response));
    }
}
