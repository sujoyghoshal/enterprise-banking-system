package com.ebank.auth.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class AuthRateLimitFilterTest {

    private final AuthRateLimitFilter filter = new AuthRateLimitFilter(
            new RateLimitProperties(true, 2, Duration.ofMinutes(1)), new ObjectMapper(), Clock.systemUTC());

    private MockHttpServletResponse call(String method, String uri) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest(method, uri);
        req.setRemoteAddr("10.0.0.7");
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, new MockFilterChain());
        return res;
    }

    @Test
    void returns429WithRetryAfterOnceTheLoginLimitIsExceeded() throws Exception {
        assertThat(call("POST", "/api/v1/auth/login").getStatus()).isEqualTo(200);
        assertThat(call("POST", "/api/v1/auth/login").getStatus()).isEqualTo(200);

        MockHttpServletResponse limited = call("POST", "/api/v1/auth/login");
        assertThat(limited.getStatus()).isEqualTo(429);
        assertThat(limited.getHeader("Retry-After")).isNotBlank();
        assertThat(limited.getContentAsString()).contains("RATE_LIMITED");
    }

    @Test
    void doesNotLimitOtherEndpoints() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(call("GET", "/api/v1/auth/me").getStatus()).isEqualTo(200);
        }
    }
}
