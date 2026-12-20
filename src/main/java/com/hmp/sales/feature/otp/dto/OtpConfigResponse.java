package com.hmp.sales.feature.otp.dto;

/**
 * DTO phản hồi cấu hình yêu cầu xác thực OTP hiện tại của hệ thống.
 *
 * @param otpRequired {@code true} nếu bắt buộc xác thực OTP qua SMS, {@code false} nếu cho phép lưu SĐT trực tiếp
 */
public record OtpConfigResponse(
        boolean otpRequired
) {
}
