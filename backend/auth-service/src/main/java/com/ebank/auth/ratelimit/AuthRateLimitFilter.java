package com.ebank.auth.ratelimit;

import com.ebank.common.error.ProblemDetails;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/** Limits login/register/refresh attempts per client IP to slow down credential stuffing. */
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AuthRateLimitFilter.class);
    private static final Set<String> LIMITED = Set.of("/api/v1/auth/login", "/api/v1/auth/register", "/api/v1/auth/refresh");

    private final boolean enabled;
    private final FixedWindowRateLimiter limiter;
    private final ObjectMapper objectMapper;

    public AuthRateLimitFilter(RateLimitProperties props, ObjectMapper objectMapper, Clock clock) {
        this.enabled = props.enabled();
        this.limiter = new FixedWindowRateLimiter(props.maxRequests(), props.window(), clock);
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || !"POST".equals(request.getMethod()) || !LIMITED.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Remote address only: X-Forwarded-For is trusted only once the API gateway exists (Phase 3).
        long retryAfter = limiter.tryAcquire(request.getRemoteAddr() + "|" + request.getRequestURI());
        if (retryAfter == 0) {
            chain.doFilter(request, response);
            return;
        }
        log.warn("Rate limit exceeded on {}", request.getRequestURI());
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), ProblemDetails.of(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                "Too many requests. Please try again in " + retryAfter + " seconds.", request.getRequestURI()));
    }
}
