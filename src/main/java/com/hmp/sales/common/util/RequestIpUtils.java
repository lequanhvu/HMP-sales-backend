package com.hmp.sales.common.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Tiện ích trích xuất địa chỉ IP của client từ ngữ cảnh HTTP request hiện tại ({@link RequestContextHolder}).
 * <p>
 * Kiểm tra tuần tự các Proxy header phổ biến ({@code CF-Connecting-IP}, {@code X-Forwarded-For},
 * {@code X-Real-IP}) kết hợp {@code remoteAddr} (được Tomcat giải mã an toàn khi bật
 * {@code server.forward-headers-strategy=native}), chuẩn hóa địa chỉ loopback IPv6 về {@code 127.0.0.1},
 * và trả về {@code null} an toàn khi chạy từ tiến trình nền không có HTTP request.
 */
public final class RequestIpUtils {

    /** Độ dài tối đa của địa chỉ IP (hỗ trợ cả IPv4 và IPv6-mapped IPv4). */
    public static final int MAX_IP_LENGTH = 45;

    private static final String HEADER_CF_CONNECTING_IP = "CF-Connecting-IP";
    private static final String HEADER_X_FORWARDED_FOR = "X-Forwarded-For";
    private static final String HEADER_X_REAL_IP = "X-Real-IP";
    private static final String UNKNOWN_VALUE = "unknown";

    private RequestIpUtils() {
        throw new UnsupportedOperationException("Lớp tiện ích không thể khởi tạo instance.");
    }

    /**
     * Trích xuất địa chỉ IP của client đang thực hiện HTTP request hiện tại.
     *
     * @return chuỗi IP đã chuẩn hóa (tối đa 45 ký tự), hoặc {@code null} nếu không có HTTP request context
     */
    public static String resolveCurrentClientIp() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {
            return null;
        }
        return extractClientIp(servletAttributes.getRequest());
    }

    /**
     * Trích xuất và chuẩn hóa địa chỉ IP từ {@link HttpServletRequest}.
     *
     * @param request đối tượng HTTP request
     * @return địa chỉ IP đã chuẩn hóa, hoặc {@code null} nếu không xác định được
     */
    public static String extractClientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }

        String candidate = sanitizeIp(request.getHeader(HEADER_CF_CONNECTING_IP));
        if (candidate == null) {
            candidate = sanitizeIp(request.getHeader(HEADER_X_FORWARDED_FOR));
        }
        if (candidate == null) {
            candidate = sanitizeIp(request.getHeader(HEADER_X_REAL_IP));
        }
        if (candidate == null) {
            candidate = sanitizeIp(request.getRemoteAddr());
        }
        if (candidate == null) {
            return null;
        }

        if ("0:0:0:0:0:0:0:1".equals(candidate) || "::1".equals(candidate)) {
            return "127.0.0.1";
        }
        return AuditValueUtils.truncate(candidate, MAX_IP_LENGTH);
    }

    private static String sanitizeIp(String rawIp) {
        if (rawIp == null) {
            return null;
        }
        String trimmed = rawIp.replaceAll("[\\r\\n\\t]", "").trim();
        if (trimmed.isEmpty() || UNKNOWN_VALUE.equalsIgnoreCase(trimmed)) {
            return null;
        }
        int commaIdx = trimmed.indexOf(',');
        if (commaIdx > 0) {
            trimmed = trimmed.substring(0, commaIdx).trim();
        }
        return trimmed.isEmpty() ? null : trimmed;
    }
}
