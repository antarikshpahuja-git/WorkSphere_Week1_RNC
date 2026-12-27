package com.worksphere.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Single-instance fixed-window rate limiter strictly for POST /api/profile/avatar.
 *
 * Runs AFTER JwtAuthenticationFilter so throttling is enforced per authenticated user ID
 * and rejects excess uploads BEFORE Spring buffers multipart request payloads.
 * Ordinary profile reads (GET /api/profile/avatar/{userId}), deletions (DELETE), and
 * theme preference updates (PATCH /api/profile/preferences) are never blocked by this filter.
 */
public class AvatarUploadRateLimitFilter extends OncePerRequestFilter {

    private static final String AVATAR_UPLOAD_PATH = "/api/profile/avatar";

    private final boolean enabled;
    private final int maxRequests;
    private final long windowSeconds;
    private final int maxBuckets;
    private final Clock clock;

    private final ConcurrentHashMap<String, WindowBucket> buckets = new ConcurrentHashMap<>();
    // Upper bound on buckets.size(): slots are reserved before insertion and released after removal.
    private final AtomicInteger bucketCount = new AtomicInteger(0);

    public AvatarUploadRateLimitFilter(
            boolean enabled,
            int maxRequests,
            long windowSeconds,
            int maxBuckets,
            Clock clock
    ) {
        if (maxRequests <= 0 || windowSeconds <= 0 || maxBuckets <= 0) {
            throw new IllegalArgumentException("Avatar upload rate limit settings must be positive.");
        }
        this.enabled = enabled;
        this.maxRequests = maxRequests;
        this.windowSeconds = windowSeconds;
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
        return !AVATAR_UPLOAD_PATH.equals(extractPath(request));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser user)
                || user.getId() == null) {
            // Leave unauthenticated handling to Spring Security's entry point (401)
            filterChain.doFilter(request, response);
            return;
        }

        String key = "avatar-upload:" + user.getId();
        long nowSeconds = clock.instant().getEpochSecond();
        long retryAfterSeconds = tryAcquire(key, nowSeconds);
        if (retryAfterSeconds > 0) {
            writeTooManyRequests(response, extractPath(request), retryAfterSeconds);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static String extractPath(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
        }
        return path;
    }

    private long tryAcquire(String key, long nowSeconds) {
        long[] retryAfter = new long[1];
        if (tryAcquireExisting(key, nowSeconds, retryAfter)) {
            return retryAfter[0];
        }

        if (!tryReserveSlot()) {
            evictExpired(nowSeconds);
            if (!tryReserveSlot()) {
                // A concurrent thread may have created this user's bucket while slots filled up.
                if (tryAcquireExisting(key, nowSeconds, retryAfter)) {
                    return retryAfter[0];
                }
                return Math.max(1L, Math.min(windowSeconds, 60L));
            }
        }

        boolean[] inserted = new boolean[1];
        try {
            buckets.compute(key, (k, existing) -> {
                if (existing == null) {
                    inserted[0] = true;
                    retryAfter[0] = 0L;
                    return new WindowBucket(nowSeconds, nowSeconds + windowSeconds, 1);
                }
                return evaluateExisting(existing, nowSeconds, retryAfter);
            });
        } finally {
            if (!inserted[0]) {
                bucketCount.decrementAndGet();
            }
        }
        return retryAfter[0];
    }

    private boolean tryAcquireExisting(String key, long nowSeconds, long[] retryAfter) {
        WindowBucket updated = buckets.computeIfPresent(
                key,
                (k, existing) -> evaluateExisting(existing, nowSeconds, retryAfter)
        );
        return updated != null;
    }

    private WindowBucket evaluateExisting(WindowBucket existing, long nowSeconds, long[] retryAfter) {
        if (nowSeconds >= existing.windowEndEpochSeconds()) {
            retryAfter[0] = 0L;
            return new WindowBucket(nowSeconds, nowSeconds + windowSeconds, 1);
        }
        if (existing.count() >= maxRequests) {
            retryAfter[0] = Math.max(1L, existing.windowEndEpochSeconds() - nowSeconds);
            return existing;
        }
        retryAfter[0] = 0L;
        return new WindowBucket(
                existing.windowStartEpochSeconds(),
                existing.windowEndEpochSeconds(),
                existing.count() + 1
        );
    }

    private boolean tryReserveSlot() {
        while (true) {
            int current = bucketCount.get();
            if (current >= maxBuckets) {
                return false;
            }
            if (bucketCount.compareAndSet(current, current + 1)) {
                return true;
            }
        }
    }

    void evictExpired(long nowSeconds) {
        for (String key : buckets.keySet()) {
            boolean[] removed = new boolean[1];
            buckets.computeIfPresent(key, (k, existing) -> {
                if (nowSeconds >= existing.windowEndEpochSeconds()) {
                    removed[0] = true;
                    return null;
                }
                return existing;
            });
            if (removed[0]) {
                bucketCount.decrementAndGet();
            }
        }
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

        String safePath = path == null ? "" : path.replace("\\", "\\\\").replace("\"", "\\\"");
        String body = """
                {"timestamp":"%s","status":429,"error":"Too Many Requests","message":"Too many avatar upload requests. Please wait %d seconds and try again.","path":"%s","fieldErrors":{}}
                """.formatted(Instant.now(), retryAfterSeconds, safePath).trim();

        response.getWriter().write(body);
    }

    private record WindowBucket(long windowStartEpochSeconds, long windowEndEpochSeconds, int count) {
    }
}
