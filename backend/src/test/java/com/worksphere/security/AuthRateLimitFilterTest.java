package com.worksphere.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class AuthRateLimitFilterTest {

    @Test
    void loginRequestsExceedingThresholdReturn429AndResetAfterWindow() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-25T10:00:00Z"));
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 2, 60, 5, 60, 100, clock);
        FilterChain chain = mock(FilterChain.class);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = postRequest("/api/auth/login", "203.0.113.10");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            assertThat(res.getStatus()).isEqualTo(HttpStatus.OK.value());
        }

        // Third request in same window is rate-limited
        MockHttpServletResponse blocked = new MockHttpServletResponse();
        filter.doFilter(postRequest("/api/auth/login", "203.0.113.10"), blocked, chain);
        assertThat(blocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(blocked.getHeader(HttpHeaders.RETRY_AFTER)).isNotBlank();
        assertThat(blocked.getContentAsString()).contains("\"status\":429").contains("Too Many Requests");

        // Advancing past the window restores access for the legitimate user
        clock.advanceSeconds(60);
        MockHttpServletResponse recovered = new MockHttpServletResponse();
        filter.doFilter(postRequest("/api/auth/login", "203.0.113.10"), recovered, chain);
        assertThat(recovered.getStatus()).isEqualTo(HttpStatus.OK.value());

        verify(chain, times(3)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void refreshEndpointUsesIndependentThresholdAndBucket() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-25T10:00:00Z"));
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 1, 60, 2, 60, 100, clock);
        FilterChain chain = mock(FilterChain.class);

        // Exhaust login bucket
        filter.doFilter(postRequest("/api/auth/login", "198.51.100.5"), new MockHttpServletResponse(), chain);
        MockHttpServletResponse loginBlocked = new MockHttpServletResponse();
        filter.doFilter(postRequest("/api/auth/login", "198.51.100.5"), loginBlocked, chain);
        assertThat(loginBlocked.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());

        // Refresh bucket for same IP still allows 2 requests
        MockHttpServletResponse r1 = new MockHttpServletResponse();
        MockHttpServletResponse r2 = new MockHttpServletResponse();
        MockHttpServletResponse r3 = new MockHttpServletResponse();
        filter.doFilter(postRequest("/api/auth/refresh", "198.51.100.5"), r1, chain);
        filter.doFilter(postRequest("/api/auth/refresh", "198.51.100.5"), r2, chain);
        filter.doFilter(postRequest("/api/auth/refresh", "198.51.100.5"), r3, chain);

        assertThat(r1.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(r2.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(r3.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void spoofedForwardedHeadersDoNotBypassRateLimit() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-25T10:00:00Z"));
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 1, 60, 5, 60, 100, clock);
        FilterChain chain = mock(FilterChain.class);

        MockHttpServletRequest req1 = postRequest("/api/auth/login", "192.0.2.42");
        req1.addHeader("X-Forwarded-For", "1.1.1.1");
        req1.addHeader("CF-Connecting-IP", "1.1.1.1");
        filter.doFilter(req1, new MockHttpServletResponse(), chain);

        MockHttpServletRequest req2 = postRequest("/api/auth/login", "192.0.2.42");
        req2.addHeader("X-Forwarded-For", "8.8.8.8");
        req2.addHeader("CF-Connecting-IP", "8.8.8.8");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, chain);

        assertThat(res2.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void bucketCapSweepsExpiredEntriesAndFailsClosedWhenSaturated() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-25T10:00:00Z"));
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 5, 60, 5, 60, 2, clock);
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(postRequest("/api/auth/login", "10.0.0.1"), new MockHttpServletResponse(), chain);
        filter.doFilter(postRequest("/api/auth/login", "10.0.0.2"), new MockHttpServletResponse(), chain);

        // Third distinct IP rejected while both buckets are active
        MockHttpServletResponse saturated = new MockHttpServletResponse();
        filter.doFilter(postRequest("/api/auth/login", "10.0.0.3"), saturated, chain);
        assertThat(saturated.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());

        // After window expires, expired buckets are swept so new IP succeeds
        clock.advanceSeconds(60);
        MockHttpServletResponse allowed = new MockHttpServletResponse();
        filter.doFilter(postRequest("/api/auth/login", "10.0.0.3"), allowed, chain);
        assertThat(allowed.getStatus()).isEqualTo(HttpStatus.OK.value());
    }

    @Test
    void nonTargetEndpointsAndMethodsBypassFilter() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-25T10:00:00Z"));
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 1, 60, 1, 60, 10, clock);
        FilterChain chain = mock(FilterChain.class);

        MockHttpServletRequest getLogin = new MockHttpServletRequest("GET", "/api/auth/login");
        getLogin.setServletPath("/api/auth/login");
        filter.doFilter(getLogin, new MockHttpServletResponse(), chain);

        MockHttpServletRequest getTasks = new MockHttpServletRequest("GET", "/api/tasks");
        getTasks.setServletPath("/api/tasks");
        filter.doFilter(getTasks, new MockHttpServletResponse(), chain);

        verify(chain, times(2)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void forgotAndResetPasswordEndpointsAreIndependentlyRateLimited() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-25T10:00:00Z"));
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 10, 60, 10, 60, 2, 60, 3, 60, 100, clock);
        FilterChain chain = mock(FilterChain.class);

        MockHttpServletResponse f1 = new MockHttpServletResponse();
        MockHttpServletResponse f2 = new MockHttpServletResponse();
        MockHttpServletResponse f3 = new MockHttpServletResponse();
        filter.doFilter(postRequest("/api/auth/forgot-password", "203.0.113.55"), f1, chain);
        filter.doFilter(postRequest("/api/auth/forgot-password", "203.0.113.55"), f2, chain);
        filter.doFilter(postRequest("/api/auth/forgot-password", "203.0.113.55"), f3, chain);
        assertThat(f1.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(f2.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(f3.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());

        MockHttpServletResponse r1 = new MockHttpServletResponse();
        MockHttpServletResponse r2 = new MockHttpServletResponse();
        MockHttpServletResponse r3 = new MockHttpServletResponse();
        MockHttpServletResponse r4 = new MockHttpServletResponse();
        filter.doFilter(postRequest("/api/auth/reset-password/validate", "203.0.113.55"), r1, chain);
        filter.doFilter(postRequest("/api/auth/reset-password/validate", "203.0.113.55"), r2, chain);
        filter.doFilter(postRequest("/api/auth/reset-password", "203.0.113.55"), r3, chain);
        filter.doFilter(postRequest("/api/auth/reset-password/validate", "203.0.113.55"), r4, chain);
        assertThat(r1.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(r2.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(r3.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(r4.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    }

    @Test
    void rejectsNonPositiveConfiguration() {
        assertThatThrownBy(() -> new AuthRateLimitFilter(true, 0, 60, 10, 60, 100, Clock.systemUTC()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuthRateLimitFilter(true, 10, 60, 10, 0, 100, Clock.systemUTC()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuthRateLimitFilter(true, 10, 60, 10, 60, 0, Clock.systemUTC()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static MockHttpServletRequest postRequest(String path, String remoteAddr) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setServletPath(path);
        request.setRemoteAddr(remoteAddr);
        return request;
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant initial) {
            this.instant = initial;
        }

        void advanceSeconds(long seconds) {
            this.instant = this.instant.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
