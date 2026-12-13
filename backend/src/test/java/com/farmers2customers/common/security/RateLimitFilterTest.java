package com.farmers2customers.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.ObjectMapper;

class RateLimitFilterTest {

    private static RateLimitFilter newFilter() {
        SecurityProperties props = new SecurityProperties();
        props.setRateLimitEnabled(true);
        return new RateLimitFilter(props, new ObjectMapper(), new LocalRateLimiter());
    }

    @Test
    void storeDiscovery_allowsNormalUsage_thenThrottlesAnonymousAndAuthenticated() throws Exception {
        RateLimitFilter filter = newFilter();

        // Legitimate address selection (multiple calls) succeeds with rate-limit headers.
        for (int i = 0; i < 60; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/store-discovery");
            req.setRemoteAddr("10.0.0.5");
            if (i % 2 == 1) {
                req.addHeader("Authorization", "Bearer test-token");
            }
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(res.getHeader("RateLimit-Limit")).isEqualTo("60");
        }

        // 61st request from same IP (even authenticated) is throttled with 429 + headers.
        MockHttpServletRequest throttled = new MockHttpServletRequest("POST", "/api/v1/store-discovery");
        throttled.setRemoteAddr("10.0.0.5");
        throttled.addHeader("Authorization", "Bearer test-token");
        MockHttpServletResponse deniedRes = new MockHttpServletResponse();
        filter.doFilter(throttled, deniedRes, new MockFilterChain());

        assertThat(deniedRes.getStatus()).isEqualTo(429);
        assertThat(deniedRes.getHeader("Retry-After")).isNotBlank();
        assertThat(deniedRes.getHeader("RateLimit-Remaining")).isEqualTo("0");
        assertThat(deniedRes.getContentAsString()).contains("RATE_LIMITED");
    }

    @Test
    void adminMcp_throttlesAfterLimit() throws Exception {
        RateLimitFilter filter = newFilter();

        for (int i = 0; i < 60; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/admin/mcp");
            req.setRemoteAddr("10.0.0.99");
            req.addHeader("Authorization", "Bearer staff-token");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
            assertThat(res.getHeader("RateLimit-Limit")).isEqualTo("60");
        }

        MockHttpServletRequest throttled = new MockHttpServletRequest("POST", "/api/v1/admin/mcp");
        throttled.setRemoteAddr("10.0.0.99");
        throttled.addHeader("Authorization", "Bearer staff-token");
        MockHttpServletResponse deniedRes = new MockHttpServletResponse();
        filter.doFilter(throttled, deniedRes, new MockFilterChain());

        assertThat(deniedRes.getStatus()).isEqualTo(429);
        assertThat(deniedRes.getHeader("RateLimit-Remaining")).isEqualTo("0");
        assertThat(deniedRes.getContentAsString()).contains("RATE_LIMITED");
    }
}
