package com.worksphere.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single-instance fixed-window rate limiter for authentication endpoints:
 * - POST /api/auth/login
 * - POST /api/auth/refresh
 *
 * Security notes:
 * - Uses request.getRemoteAddr() only; never trusts arbitrary client-supplied forwarded IP headers.
 * - Never stores raw passwords, JWTs, or refresh tokens (keys contain only endpoint scope + remote address).
 * - Enforces a bounded bucket map to prevent unbounded memory growth under floods.
 * - Fixed windows reset automatically so legitimate users are never blocked permanently.
 */
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final String LOGIN_PATH = "/api/auth/login";
    private static final String REFRESH_PATH = "/api/auth/refresh";

    private final boolean enabled;
    private final int loginMaxRequests;
    private final long loginWindowSeconds;
    private final int refreshMaxRequests;
    private final long refreshWindowSeconds;
    private final int maxBuckets;
    private final Clock clock;

    private final ConcurrentHashMap<String, WindowBucket> buckets = new ConcurrentHashMap<>();

    public AuthRateLimitFilter(
            boolean enabled,
            int loginMaxRequests,
            long loginWindowSeconds,
            int refreshMaxRequests,
            long refreshWindowSeconds,
            int maxBuckets,
            Clock clock
    ) {
        if (loginMaxRequests <= 0 || loginWindowSeconds <= 0
                || refreshMaxRequests <= 0 || refreshWindowSeconds <= 0
                || maxBuckets <= 0) {
            throw new IllegalArgumentException("Rate limit thresholds and maxBuckets must be positive.");
        }
        this.enabled = enabled;
        this.loginMaxRequests = loginMaxRequests;
        this.loginWindowSeconds = loginWindowSeconds;
        this.refreshMaxRequests = refreshMaxRequests;
        this.refreshWindowSeconds = refreshWindowSeconds;
        this.maxBuckets = maxBuckets;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled) {
            return true;
        }
        if (!HttpMethod.POST.matches(request.getMethod())) {
            return true;
        }
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
        }
        return !LOGIN_PATH.equals(path) && !REFRESH_PATH.equals(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
        }

        boolean isLogin = LOGIN_PATH.equals(path);
        String scope = isLogin ? "login" : "refresh";
        int maxRequests = isLogin ? loginMaxRequests : refreshMaxRequests;
        long windowSeconds = isLogin ? loginWindowSeconds : refreshWindowSeconds;

        String clientAddr = normalizeClientAddress(request.getRemoteAddr());
        String key = scope + ":" + clientAddr;
        long nowSeconds = clock.instant().getEpochSecond();

        long retryAfterSeconds = tryAcquire(key, maxRequests, windowSeconds, nowSeconds);
        if (retryAfterSeconds > 0) {
            writeTooManyRequests(response, path, retryAfterSeconds);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private long tryAcquire(String key, int maxRequests, long windowSeconds, long nowSeconds) {
        WindowBucket existing = buckets.get(key);
        if (existing == null) {
            if (buckets.size() >= maxBuckets) {
                evictExpired(nowSeconds);
            }
            if (buckets.size() >= maxBuckets) {
                // Fail closed when all bucket slots are actively occupied to prevent memory exhaustion
                return Math.max(1L, Math.min(windowSeconds, 60L));
            }
            WindowBucket created = new WindowBucket(nowSeconds, windowSeconds);
            WindowBucket raced = buckets.putIfAbsent(key, created);
            existing = raced != null ? raced : created;
        }

        synchronized (existing) {
            if (nowSeconds >= existing.windowEndEpochSeconds) {
                existing.windowStartEpochSeconds = nowSeconds;
                existing.windowEndEpochSeconds = nowSeconds + windowSeconds;
                existing.count = 1;
                return 0L;
            }
            if (existing.count >= maxRequests) {
                return Math.max(1L, existing.windowEndEpochSeconds - nowSeconds);
            }
            existing.count++;
            return 0L;
        }
    }

    private void evictExpired(long nowSeconds) {
        Iterator<Map.Entry<String, WindowBucket>> iterator = buckets.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, WindowBucket> entry = iterator.next();
            WindowBucket bucket = entry.getValue();
            synchronized (bucket) {
                if (nowSeconds >= bucket.windowEndEpochSeconds) {
                    iterator.remove();
                }
            }
        }
    }

    private static String normalizeClientAddress(String remoteAddr) {
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return "unknown";
        }
        return remoteAddr.trim();
    }

    private static void writeTooManyRequests(
            HttpServletResponse response,
            String path,
            long retryAfterSeconds
    ) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        String safePath = escapeJson(path);
        String body = """
                {"timestamp":"%s","status":429,"error":"Too Many Requests","message":"Too many authentication requests. Please wait %d seconds and try again.","path":"%s","fieldErrors":{}}
                """.formatted(Instant.now(), retryAfterSeconds, safePath).trim();

        response.getWriter().write(body);
    }

    private static String escapeJson(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static final class WindowBucket {
        private long windowStartEpochSeconds;
        private long windowEndEpochSeconds;
        private int count;

        private WindowBucket(long nowSeconds, long windowSeconds) {
            this.windowStartEpochSeconds = nowSeconds;
            this.windowEndEpochSeconds = nowSeconds + windowSeconds;
            this.count = 0;
        }
    }
}
