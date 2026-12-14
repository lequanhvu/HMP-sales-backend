package com.hmp.sales.common.util;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Ngữ cảnh kỹ thuật của HTTP request được trích xuất ngay trên luồng HTTP chính
 * (trước khi chuyển sang pha {@code AFTER_COMMIT} hoặc tác vụ bất đồng bộ).
 *
 * @param ipAddress  địa chỉ IP client
 * @param userAgent  chuỗi {@code User-Agent} gốc (tối đa 512 ký tự)
 * @param deviceInfo chuỗi thiết bị/trình duyệt đã phân tích thân thiện
 * @param httpMethod phương thức HTTP (GET, POST, PUT, PATCH, DELETE...)
 * @param endpoint   đường dẫn URI của API được gọi
 */
public record RequestAuditContext(
        String ipAddress,
        String userAgent,
        String deviceInfo,
        String httpMethod,
        String endpoint
) {

    private static final Logger log = LoggerFactory.getLogger(RequestAuditContext.class);

    /**
     * Thu thập toàn bộ ngữ cảnh HTTP hiện tại từ {@link RequestContextHolder}.
     * <p>
     * Được bọc phòng vệ {@link Throwable} tuyệt đối để đảm bảo bất kỳ lỗi trích xuất metadata nào
     * cũng không bao giờ làm hỏng giao dịch nghiệp vụ chính.
     *
     * @return {@link RequestAuditContext} đã chuẩn hóa
     */
    public static RequestAuditContext captureCurrent() {
        try {
            RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
            if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {
                return new RequestAuditContext(null, null, UserAgentUtils.SYSTEM_DEVICE, null, null);
            }

            HttpServletRequest request = servletAttributes.getRequest();
            if (request == null) {
                return new RequestAuditContext(null, null, UserAgentUtils.SYSTEM_DEVICE, null, null);
            }

            String ipAddress = RequestIpUtils.extractClientIp(request);
            String rawUserAgent = request.getHeader("User-Agent");
            String userAgent = UserAgentUtils.sanitizeRawUserAgent(rawUserAgent);
            String deviceInfo = UserAgentUtils.parseDeviceInfo(rawUserAgent);
            String httpMethod = AuditValueUtils.truncate(request.getMethod(), 16);
            String endpoint = AuditValueUtils.truncate(request.getRequestURI(), 255);

            return new RequestAuditContext(ipAddress, userAgent, deviceInfo, httpMethod, endpoint);
        } catch (Throwable t) {
            log.warn("[RequestAuditContext] Không thể thu thập metadata HTTP cho nhật ký, dùng giá trị mặc định: {}", t.toString());
            return new RequestAuditContext(null, null, UserAgentUtils.UNKNOWN_DEVICE, null, null);
        }
    }
}
