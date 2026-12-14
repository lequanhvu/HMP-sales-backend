package com.hmp.sales.common.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RequestIpUtils Unit Tests")
class RequestIpUtilsTest {

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("resolveCurrentClientIp - Trả về null khi không có HTTP request context")
    void resolveCurrentClientIp_noRequestContext_returnsNull() {
        RequestContextHolder.resetRequestAttributes();
        assertThat(RequestIpUtils.resolveCurrentClientIp()).isNull();
    }

    @Test
    @DisplayName("resolveCurrentClientIp - Trích xuất đúng IPv4 từ remoteAddr")
    void resolveCurrentClientIp_ipv4_returnsAddress() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.113.152.10");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertThat(RequestIpUtils.resolveCurrentClientIp()).isEqualTo("203.113.152.10");
    }

    @Test
    @DisplayName("resolveCurrentClientIp - Chuẩn hóa IPv6 loopback về 127.0.0.1")
    void resolveCurrentClientIp_ipv6Loopback_normalizesToLocalhost() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("0:0:0:0:0:0:0:1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertThat(RequestIpUtils.resolveCurrentClientIp()).isEqualTo("127.0.0.1");
    }

    @Test
    @DisplayName("resolveCurrentClientIp - Ưu tiên CF-Connecting-IP khi có và hợp lệ")
    void resolveCurrentClientIp_cloudflareHeader_returnsHeaderIp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.5");
        request.addHeader("CF-Connecting-IP", "14.161.22.88");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertThat(RequestIpUtils.resolveCurrentClientIp()).isEqualTo("14.161.22.88");
    }
}
