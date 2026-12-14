package com.hmp.sales.common.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua_parser.Client;
import ua_parser.OS;
import ua_parser.Parser;
import ua_parser.UserAgent;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tiện ích phân tích chuỗi {@code User-Agent} thành thông tin thiết bị/trình duyệt thân thiện.
 * <p>
 * Khởi tạo {@link Parser} của {@code uap-java} dạng Singleton bên trong lớp tĩnh lồng nhau
 * ({@code UaParserHolder}) kèm cơ chế phòng vệ {@link Throwable} và bộ phân tích dự phòng,
 * bảo đảm lỗi nạp thư viện (ví dụ hot-reload chưa restart JVM) không bao giờ làm gián đoạn nghiệp vụ chính.
 */
public final class UserAgentUtils {

    private static final Logger log = LoggerFactory.getLogger(UserAgentUtils.class);

    /** Độ dài tối đa lưu trữ chuỗi User-Agent gốc. */
    public static final int MAX_USER_AGENT_LENGTH = 512;
    /** Độ dài tối đa lưu trữ chuỗi thiết bị đã phân tích. */
    public static final int MAX_DEVICE_INFO_LENGTH = 150;
    /** Giá trị mặc định khi request không gửi kèm header User-Agent hoặc chuỗi rỗng. */
    public static final String UNKNOWN_DEVICE = "Không xác định";
    /** Giá trị mặc định cho các tác vụ tự động chạy nền không qua HTTP. */
    public static final String SYSTEM_DEVICE = "Hệ thống (Tự động)";

    private static final Pattern EDGE_PATTERN = Pattern.compile("Edg(?:A|iOS)?/(\\d+)");
    private static final Pattern COCCOC_PATTERN = Pattern.compile("coc_coc_browser/(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern CHROME_PATTERN = Pattern.compile("(?:Chrome|CriOS)/(\\d+)");
    private static final Pattern FIREFOX_PATTERN = Pattern.compile("(?:Firefox|FxiOS)/(\\d+)");
    private static final Pattern SAFARI_VERSION_PATTERN = Pattern.compile("Version/(\\d+)");
    private static final Pattern IOS_VERSION_PATTERN = Pattern.compile("OS (\\d+)_");
    private static final Pattern ANDROID_VERSION_PATTERN = Pattern.compile("Android (\\d+)");

    private static volatile boolean uapAvailable = true;

    private UserAgentUtils() {
        throw new UnsupportedOperationException("Lớp tiện ích không thể khởi tạo instance.");
    }

    /**
     * Phân tích chuỗi {@code User-Agent} thô thành mô tả ngắn gọn thân thiện bằng tiếng Việt.
     *
     * @param rawUserAgent giá trị header {@code User-Agent}
     * @return chuỗi mô tả thiết bị/trình duyệt (VD: {@code "Chrome 131 trên Windows 10"}),
     *         hoặc {@code "Không xác định"} nếu đầu vào rỗng/{@code null}
     */
    public static String parseDeviceInfo(String rawUserAgent) {
        if (rawUserAgent == null || rawUserAgent.isBlank()) {
            return UNKNOWN_DEVICE;
        }
        String normalized = rawUserAgent.trim();
        String lower = normalized.toLowerCase(Locale.ROOT);

        if (lower.contains("postmanruntime")) {
            return "Postman API Client";
        }
        if (lower.contains("insomnia")) {
            return "Insomnia API Client";
        }
        if (lower.startsWith("curl/")) {
            return "cURL CLI";
        }

        if (uapAvailable) {
            try {
                String parsed = UaParserHolder.parse(normalized);
                if (parsed != null) {
                    return AuditValueUtils.truncate(parsed, MAX_DEVICE_INFO_LENGTH);
                }
            } catch (LinkageError e) {
                uapAvailable = false;
                log.warn("[UserAgentUtils] Thư viện uap-java chưa được nạp vào JVM classpath (cần restart ứng dụng). Chuyển sang bộ phân tích dự phòng: {}", e.toString());
            } catch (Throwable t) {
                log.debug("[UserAgentUtils] Lỗi phân tích User-Agent qua uap-java, dùng fallback: {}", t.getMessage());
            }
        }

        return AuditValueUtils.truncate(parseFallback(normalized), MAX_DEVICE_INFO_LENGTH);
    }

    /**
     * Làm sạch và giới hạn độ dài chuỗi {@code User-Agent} gốc để lưu trữ an toàn.
     *
     * @param rawUserAgent giá trị header {@code User-Agent} thô
     * @return chuỗi đã làm sạch (tối đa 512 ký tự), hoặc {@code null} nếu rỗng/{@code null}
     */
    public static String sanitizeRawUserAgent(String rawUserAgent) {
        if (rawUserAgent == null) {
            return null;
        }
        String cleaned = rawUserAgent.replaceAll("[\\r\\n\\t]", " ").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        return AuditValueUtils.truncate(cleaned, MAX_USER_AGENT_LENGTH);
    }

    /**
     * Bộ phân tích dự phòng không phụ thuộc thư viện ngoài khi JVM chưa restart nạp JAR mới.
     */
    private static String parseFallback(String ua) {
        String browser = detectFallbackBrowser(ua);
        String os = detectFallbackOs(ua);
        if (browser != null && os != null) {
            return browser + " trên " + os;
        }
        if (browser != null) {
            return browser;
        }
        if (os != null) {
            return os;
        }
        return UNKNOWN_DEVICE;
    }

    private static String detectFallbackBrowser(String ua) {
        Matcher coccoc = COCCOC_PATTERN.matcher(ua);
        if (coccoc.find()) {
            return "Cốc Cốc " + coccoc.group(1);
        }
        Matcher edge = EDGE_PATTERN.matcher(ua);
        if (edge.find()) {
            return "Edge " + edge.group(1);
        }
        Matcher firefox = FIREFOX_PATTERN.matcher(ua);
        if (firefox.find()) {
            return "Firefox " + firefox.group(1);
        }
        Matcher chrome = CHROME_PATTERN.matcher(ua);
        if (chrome.find()) {
            return (ua.contains("Mobile") ? "Chrome Mobile " : "Chrome ") + chrome.group(1);
        }
        if (ua.contains("Safari")) {
            Matcher ver = SAFARI_VERSION_PATTERN.matcher(ua);
            String prefix = (ua.contains("Mobile") || ua.contains("iPhone") || ua.contains("iPad"))
                    ? "Mobile Safari"
                    : "Safari";
            return ver.find() ? prefix + " " + ver.group(1) : prefix;
        }
        return null;
    }

    private static String detectFallbackOs(String ua) {
        if (ua.contains("iPhone")) {
            Matcher m = IOS_VERSION_PATTERN.matcher(ua);
            return m.find() ? "iPhone (iOS " + m.group(1) + ")" : "iPhone (iOS)";
        }
        if (ua.contains("iPad")) {
            Matcher m = IOS_VERSION_PATTERN.matcher(ua);
            return m.find() ? "iPad (iOS " + m.group(1) + ")" : "iPad (iOS)";
        }
        Matcher android = ANDROID_VERSION_PATTERN.matcher(ua);
        if (android.find()) {
            return "Android " + android.group(1);
        }
        if (ua.contains("Windows NT 10.0")) {
            return "Windows 10";
        }
        if (ua.contains("Windows")) {
            return "Windows";
        }
        if (ua.contains("Mac OS X")) {
            return "macOS";
        }
        if (ua.contains("Linux")) {
            return "Linux";
        }
        return null;
    }

    /**
     * Lớp tĩnh lồng nhau giữ Singleton {@link Parser} của {@code uap-java}.
     * Chỉ được JVM ClassLoader nạp khi gọi {@link #parse(String)} bên trong khối bảo vệ.
     */
    private static final class UaParserHolder {

        private static final Parser UA_PARSER = new Parser();

        private UaParserHolder() {
        }

        static String parse(String normalized) {
            Client client = UA_PARSER.parse(normalized);
            String browser = formatBrowser(client.userAgent);
            String os = formatOs(client.os, client.device != null ? client.device.family : null);

            if (browser != null && os != null) {
                return browser + " trên " + os;
            }
            if (browser != null) {
                return browser;
            }
            if (os != null) {
                return os;
            }
            return UNKNOWN_DEVICE;
        }

        private static String formatBrowser(UserAgent ua) {
            if (ua == null || ua.family == null || ua.family.isBlank() || "Other".equalsIgnoreCase(ua.family)) {
                return null;
            }
            String family = "Coc Coc".equalsIgnoreCase(ua.family) ? "Cốc Cốc" : ua.family;
            if (ua.major != null && !ua.major.isBlank()) {
                return family + " " + ua.major;
            }
            return family;
        }

        private static String formatOs(OS os, String deviceFamily) {
            if (os == null || os.family == null || os.family.isBlank() || "Other".equalsIgnoreCase(os.family)) {
                return null;
            }
            String osLabel = os.major != null && !os.major.isBlank()
                    ? os.family + " " + os.major
                    : os.family;

            if ("iOS".equalsIgnoreCase(os.family) && deviceFamily != null && !deviceFamily.isBlank()
                    && !"Other".equalsIgnoreCase(deviceFamily)) {
                return deviceFamily + " (" + osLabel + ")";
            }
            return osLabel;
        }
    }
}
