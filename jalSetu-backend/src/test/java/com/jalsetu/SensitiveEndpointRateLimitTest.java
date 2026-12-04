package com.jalsetu;

import com.jalsetu.common.SensitiveEndpointRateLimit;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class SensitiveEndpointRateLimitTest {
    @Test
    void limitsRepeatedLoginAttemptsPerAddressAndWindow() throws Exception {
        SensitiveEndpointRateLimit limiter = new SensitiveEndpointRateLimit();
        for (int i = 0; i < 10; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            assertThat(limiter.preHandle(request(), response, new Object())).isTrue();
        }
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        assertThat(limiter.preHandle(request(), blocked, new Object())).isFalse();
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getContentAsString()).contains("Too many requests");
    }

    private MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.setRemoteAddr("192.0.2.10");
        return request;
    }
}
