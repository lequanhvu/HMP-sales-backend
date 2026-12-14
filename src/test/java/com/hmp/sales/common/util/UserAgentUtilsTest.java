package com.hmp.sales.common.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("UserAgentUtils Unit Tests")
class UserAgentUtilsTest {

    @Test
    @DisplayName("parseDeviceInfo - Trả về 'Không xác định' khi null hoặc rỗng")
    void parseDeviceInfo_nullOrBlank_returnsUnknown() {
        assertThat(UserAgentUtils.parseDeviceInfo(null)).isEqualTo("Không xác định");
        assertThat(UserAgentUtils.parseDeviceInfo("   ")).isEqualTo("Không xác định");
    }

    @Test
    @DisplayName("parseDeviceInfo - Phân tích chính xác Chrome trên Windows 10")
    void parseDeviceInfo_chromeWindows_parsesCorrectly() {
        String ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
        assertThat(UserAgentUtils.parseDeviceInfo(ua)).isEqualTo("Chrome 131 trên Windows 10");
    }

    @Test
    @DisplayName("parseDeviceInfo - Phân tích chính xác Mobile Safari trên iPhone")
    void parseDeviceInfo_mobileSafariIos_parsesCorrectly() {
        String ua = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1";
        assertThat(UserAgentUtils.parseDeviceInfo(ua)).isEqualTo("Mobile Safari 18 trên iPhone (iOS 18)");
    }

    @Test
    @DisplayName("parseDeviceInfo - Nhận diện Postman API Client")
    void parseDeviceInfo_postman_returnsFriendlyName() {
        assertThat(UserAgentUtils.parseDeviceInfo("PostmanRuntime/7.43.0")).isEqualTo("Postman API Client");
    }

    @Test
    @DisplayName("sanitizeRawUserAgent - Làm sạch ký tự điều khiển và cắt tối đa 512 ký tự")
    void sanitizeRawUserAgent_cleansAndTruncates() {
        String longUa = "Mozilla/5.0\r\n" + "x".repeat(600);
        String sanitized = UserAgentUtils.sanitizeRawUserAgent(longUa);
        assertThat(sanitized).doesNotContain("\r", "\n");
        assertThat(sanitized.length()).isLessThanOrEqualTo(UserAgentUtils.MAX_USER_AGENT_LENGTH);
    }
}
