package com.hmp.sales.feature.otp.controller;

import com.hmp.sales.common.exception.UnauthorizedOperationException;
import com.hmp.sales.common.response.ApiSuccessResponse;
import com.hmp.sales.common.util.SecurityUtils;
import com.hmp.sales.feature.notification.service.NotificationPlatformService;
import com.hmp.sales.feature.otp.dto.OtpConfigResponse;
import com.hmp.sales.feature.otp.dto.OtpRequest;
import com.hmp.sales.feature.otp.dto.OtpVerifyRequest;
import com.hmp.sales.feature.otp.dto.OtpVerifyResponse;
import com.hmp.sales.feature.otp.service.PhoneOtpService;
import com.hmp.sales.security.PermissionEvaluationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.security.core.Authentication;

/**
 * Controller xử lý các endpoint OTP xác thực số điện thoại.
 * <p>
 * Cung cấp 2 endpoint yêu cầu đăng nhập (Customer role):
 * <ul>
 *   <li>{@code POST /api/v1/orders/otp/request} — Gửi mã OTP đến số điện thoại.</li>
 *   <li>{@code POST /api/v1/orders/otp/verify} — Xác minh mã OTP và cập nhật số điện thoại vào tài khoản.</li>
 * </ul>
 * Controller này hoàn toàn mỏng (thin controller): không chứa business logic.
 */
@RestController
@RequestMapping({"/api/v1/me/otp", "/api/v1/orders/otp"})
public class OtpController {

    private final PhoneOtpService phoneOtpService;
    private final NotificationPlatformService notificationPlatformService;
    private final PermissionEvaluationService permissionEvaluationService;

    /**
     * Khởi tạo controller với {@link PhoneOtpService}, {@link NotificationPlatformService}
     * và {@link PermissionEvaluationService}.
     *
     * @param phoneOtpService             dịch vụ OTP
     * @param notificationPlatformService dịch vụ kiểm tra trạng thái kênh SMS
     * @param permissionEvaluationService dịch vụ kiểm tra quyền hạn động
     */
    @Autowired
    public OtpController(
            PhoneOtpService phoneOtpService,
            @Autowired(required = false) NotificationPlatformService notificationPlatformService,
            @Autowired(required = false) PermissionEvaluationService permissionEvaluationService) {
        this.phoneOtpService = phoneOtpService;
        this.notificationPlatformService = notificationPlatformService;
        this.permissionEvaluationService = permissionEvaluationService;
    }

    /**
     * Constructor tương thích cho unit test cũ.
     *
     * @param phoneOtpService dịch vụ OTP
     */
    public OtpController(PhoneOtpService phoneOtpService) {
        this(phoneOtpService, null, null);
    }

    /**
     * Kiểm tra hệ thống có đang yêu cầu xác thực OTP khi lưu số điện thoại hay không.
     *
     * @return {@link OtpConfigResponse} chứa cờ {@code otpRequired}
     */
    @GetMapping("/config")
    public ResponseEntity<ApiSuccessResponse<OtpConfigResponse>> getOtpConfig() {
        boolean otpRequired = notificationPlatformService == null
                || notificationPlatformService.isPlatformEnabled("SMS");
        return ResponseEntity.ok(ApiSuccessResponse.success(new OtpConfigResponse(otpRequired)));
    }

    /**
     * Gửi mã OTP 6 chữ số đến số điện thoại.
     * <p>
     * Áp dụng rate-limit: không gửi lại trong vòng 60 giây kể từ lần gửi trước.
     * OTP có hiệu lực trong 5 phút.
     *
     * @param request body chứa số điện thoại cần gửi OTP
     * @return {@link ApiSuccessResponse} rỗng với thông báo đã gửi thành công
     */
    @PostMapping("/request")
    public ResponseEntity<ApiSuccessResponse<Void>> requestOtp(
            @Valid @RequestBody OtpRequest request,
            HttpServletRequest httpRequest) {
        requireOnlineOrderingIfOrderOtp(httpRequest);
        phoneOtpService.sendOtp(request.phone());
        return ResponseEntity.ok(ApiSuccessResponse.success("Mã xác thực OTP đã được gửi thành công", null));
    }

    /**
     * Xác minh mã OTP người dùng nhập và lưu số điện thoại vào hồ sơ người dùng trong DB.
     * <p>
     * Nếu đúng, đánh dấu số điện thoại đã xác thực (bảo chứng 10 phút) để dùng khi tạo đơn hàng,
     * đồng thời lưu trực tiếp số điện thoại vào tài khoản người dùng trong cơ sở dữ liệu.
     * OTP bị tiêu thụ ngay sau khi xác minh thành công (không thể dùng lại).
     *
     * @param request        body chứa số điện thoại và mã OTP 6 chữ số
     * @param authentication đối tượng xác thực của người dùng hiện tại
     * @param httpRequest    request HTTP hiện tại
     * @return {@link ApiSuccessResponse} chứa {@link OtpVerifyResponse} xác nhận thành công
     */
    @PostMapping("/verify")
    public ResponseEntity<ApiSuccessResponse<OtpVerifyResponse>> verifyOtp(
            @Valid @RequestBody OtpVerifyRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        requireOnlineOrderingIfOrderOtp(httpRequest);
        Long userId = SecurityUtils.extractUserId(authentication);
        phoneOtpService.verifyOtp(request.phone(), request.otp(), userId);
        OtpVerifyResponse response = new OtpVerifyResponse(true, request.phone());
        return ResponseEntity.ok(ApiSuccessResponse.success("Xác thực số điện thoại thành công", response));
    }

    private void requireOnlineOrderingIfOrderOtp(HttpServletRequest httpRequest) {
        if (httpRequest != null
                && httpRequest.getRequestURI() != null
                && httpRequest.getRequestURI().startsWith("/api/v1/orders/otp")
                && permissionEvaluationService != null
                && !permissionEvaluationService.canPlaceOnlineOrder()) {
            throw new UnauthorizedOperationException("Chức năng đặt hàng trực tuyến hiện đang tạm đóng.");
        }
    }
}
