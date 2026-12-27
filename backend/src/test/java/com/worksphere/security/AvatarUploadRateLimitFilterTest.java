package com.worksphere.security;

import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class AvatarUploadRateLimitFilterTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rateLimitsPerAuthenticatedUserIndependently() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-27T10:00:00Z"));
        AvatarUploadRateLimitFilter filter = new AvatarUploadRateLimitFilter(true, 2, 60, 100, clock);
        FilterChain chain = mock(FilterChain.class);

        authenticate(101L, RoleName.EMPLOYEE);
        MockHttpServletResponse r1 = new MockHttpServletResponse();
        MockHttpServletResponse r2 = new MockHttpServletResponse();
        MockHttpServletResponse r3 = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/api/profile/avatar"), r1, chain);
        filter.doFilter(request("POST", "/api/profile/avatar"), r2, chain);
        filter.doFilter(request("POST", "/api/profile/avatar"), r3, chain);
        assertThat(r1.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(r2.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(r3.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(r3.getHeader(HttpHeaders.RETRY_AFTER)).isNotBlank();
        assertThat(r3.getContentAsString()).contains("\"status\":429");

        // Different authenticated user is unaffected
        authenticate(202L, RoleName.MANAGER);
        MockHttpServletResponse otherUser = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/api/profile/avatar"), otherUser, chain);
        assertThat(otherUser.getStatus()).isEqualTo(HttpStatus.OK.value());

        // Window expiry restores access for user 101
        authenticate(101L, RoleName.EMPLOYEE);
        clock.advanceSeconds(60);
        MockHttpServletResponse recovered = new MockHttpServletResponse();
        filter.doFilter(request("POST", "/api/profile/avatar"), recovered, chain);
        assertThat(recovered.getStatus()).isEqualTo(HttpStatus.OK.value());

        verify(chain, times(4)).doFilter(any(), any());
    }

    @Test
    void doesNotBlockProfileReadsDeletesOrThemeUpdates() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-27T10:00:00Z"));
        AvatarUploadRateLimitFilter filter = new AvatarUploadRateLimitFilter(true, 1, 60, 100, clock);
        FilterChain chain = mock(FilterChain.class);

        authenticate(101L, RoleName.EMPLOYEE);
        filter.doFilter(request("POST", "/api/profile/avatar"), new MockHttpServletResponse(), chain);

        // Upload limit exhausted, but GET / DELETE / PATCH must pass through freely
        MockHttpServletResponse getRes = new MockHttpServletResponse();
        MockHttpServletResponse delRes = new MockHttpServletResponse();
        MockHttpServletResponse patchRes = new MockHttpServletResponse();
        filter.doFilter(request("GET", "/api/profile/avatar/101"), getRes, chain);
        filter.doFilter(request("DELETE", "/api/profile/avatar"), delRes, chain);
        filter.doFilter(request("PATCH", "/api/profile/preferences"), patchRes, chain);

        assertThat(getRes.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(delRes.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(patchRes.getStatus()).isEqualTo(HttpStatus.OK.value());
        verify(chain, times(4)).doFilter(any(), any());
    }

    @Test
    void passesThroughUnauthenticatedRequestsForSecurityEntryPoint() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-27T10:00:00Z"));
        AvatarUploadRateLimitFilter filter = new AvatarUploadRateLimitFilter(true, 1, 60, 100, clock);
        FilterChain chain = mock(FilterChain.class);

        SecurityContextHolder.clearContext();
        filter.doFilter(request("POST", "/api/profile/avatar"), new MockHttpServletResponse(), chain);
        verify(chain, times(1)).doFilter(any(), any());
    }

    @Test
    void concurrentEvictionAndAcquisitionNeverSplitsExpiredBucket() throws Exception {
        int rounds = 200;
        int workers = 8;
        ExecutorService executor = Executors.newFixedThreadPool(workers + 1);
        try {
            for (int round = 0; round < rounds; round++) {
                MutableClock clock = new MutableClock(Instant.parse("2026-12-27T10:00:00Z"));
                AvatarUploadRateLimitFilter filter = new AvatarUploadRateLimitFilter(true, 1, 60, 10, clock);
                FilterChain chain = mock(FilterChain.class);

                // Seed and exhaust user 101's bucket, then expire it.
                authenticate(101L, RoleName.EMPLOYEE);
                MockHttpServletResponse seed = new MockHttpServletResponse();
                filter.doFilter(request("POST", "/api/profile/avatar"), seed, chain);
                assertThat(seed.getStatus()).isEqualTo(HttpStatus.OK.value());
                SecurityContextHolder.clearContext();

                clock.advanceSeconds(60);
                long nowSeconds = clock.instant().getEpochSecond();

                CyclicBarrier barrier = new CyclicBarrier(workers + 1);
                AtomicInteger allowed = new AtomicInteger();
                AtomicInteger limited = new AtomicInteger();
                List<Future<?>> futures = new ArrayList<>();

                futures.add(executor.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    filter.evictExpired(nowSeconds);
                    return null;
                }));

                for (int i = 0; i < workers; i++) {
                    futures.add(executor.submit(() -> {
                        try {
                            authenticate(101L, RoleName.EMPLOYEE);
                            MockHttpServletResponse response = new MockHttpServletResponse();
                            barrier.await(5, TimeUnit.SECONDS);
                            filter.doFilter(request("POST", "/api/profile/avatar"), response, chain);
                            if (response.getStatus() == HttpStatus.OK.value()) {
                                allowed.incrementAndGet();
                            } else if (response.getStatus() == HttpStatus.TOO_MANY_REQUESTS.value()) {
                                assertThat(response.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("60");
                                limited.incrementAndGet();
                            } else {
                                throw new AssertionError("Unexpected status: " + response.getStatus());
                            }
                            return null;
                        } finally {
                            SecurityContextHolder.clearContext();
                        }
                    }));
                }

                for (Future<?> future : futures) {
                    future.get(5, TimeUnit.SECONDS);
                }

                assertThat(allowed.get()).isEqualTo(1);
                assertThat(limited.get()).isEqualTo(workers - 1);
                assertThat(bucketMap(filter)).hasSize(1);
                assertThat(reservedBucketCount(filter)).isEqualTo(1);
                verify(chain, times(2)).doFilter(any(), any());
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentEvictionPreservesActiveBucketAndRemainingQuota() throws Exception {
        int workers = 6;
        ExecutorService executor = Executors.newFixedThreadPool(workers + 1);
        try {
            MutableClock clock = new MutableClock(Instant.parse("2026-12-27T10:00:00Z"));
            AvatarUploadRateLimitFilter filter = new AvatarUploadRateLimitFilter(true, 3, 60, 10, clock);
            FilterChain chain = mock(FilterChain.class);

            authenticate(101L, RoleName.EMPLOYEE);
            MockHttpServletResponse seed = new MockHttpServletResponse();
            filter.doFilter(request("POST", "/api/profile/avatar"), seed, chain);
            assertThat(seed.getStatus()).isEqualTo(HttpStatus.OK.value());
            SecurityContextHolder.clearContext();

            clock.advanceSeconds(10);
            long nowSeconds = clock.instant().getEpochSecond();

            CyclicBarrier barrier = new CyclicBarrier(workers + 1);
            AtomicInteger allowed = new AtomicInteger();
            AtomicInteger limited = new AtomicInteger();
            List<Future<?>> futures = new ArrayList<>();

            futures.add(executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                filter.evictExpired(nowSeconds);
                return null;
            }));

            for (int i = 0; i < workers; i++) {
                futures.add(executor.submit(() -> {
                    try {
                        authenticate(101L, RoleName.EMPLOYEE);
                        MockHttpServletResponse response = new MockHttpServletResponse();
                        barrier.await(5, TimeUnit.SECONDS);
                        filter.doFilter(request("POST", "/api/profile/avatar"), response, chain);
                        if (response.getStatus() == HttpStatus.OK.value()) {
                            allowed.incrementAndGet();
                        } else if (response.getStatus() == HttpStatus.TOO_MANY_REQUESTS.value()) {
                            assertThat(response.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("50");
                            limited.incrementAndGet();
                        } else {
                            throw new AssertionError("Unexpected status: " + response.getStatus());
                        }
                        return null;
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                }));
            }

            for (Future<?> future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }

            assertThat(allowed.get()).isEqualTo(2);
            assertThat(limited.get()).isEqualTo(4);
            assertThat(bucketMap(filter)).hasSize(1);
            assertThat(reservedBucketCount(filter)).isEqualTo(1);
            verify(chain, times(3)).doFilter(any(), any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentFirstTimeUsersNeverExceedMaxBuckets() throws Exception {
        int rounds = 50;
        int maxBuckets = 5;
        int users = 32;
        ExecutorService executor = Executors.newFixedThreadPool(users);
        try {
            for (int round = 0; round < rounds; round++) {
                MutableClock clock = new MutableClock(Instant.parse("2026-12-27T10:00:00Z"));
                AvatarUploadRateLimitFilter filter =
                        new AvatarUploadRateLimitFilter(true, 1, 60, maxBuckets, clock);
                FilterChain chain = mock(FilterChain.class);

                CyclicBarrier barrier = new CyclicBarrier(users);
                AtomicInteger allowed = new AtomicInteger();
                AtomicInteger limited = new AtomicInteger();
                List<Future<?>> futures = new ArrayList<>();

                for (long userId = 1; userId <= users; userId++) {
                    final long id = userId;
                    futures.add(executor.submit(() -> {
                        try {
                            authenticate(id, RoleName.EMPLOYEE);
                            MockHttpServletResponse response = new MockHttpServletResponse();
                            barrier.await(5, TimeUnit.SECONDS);
                            filter.doFilter(request("POST", "/api/profile/avatar"), response, chain);
                            if (response.getStatus() == HttpStatus.OK.value()) {
                                allowed.incrementAndGet();
                            } else if (response.getStatus() == HttpStatus.TOO_MANY_REQUESTS.value()) {
                                assertThat(response.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("60");
                                limited.incrementAndGet();
                            } else {
                                throw new AssertionError("Unexpected status: " + response.getStatus());
                            }
                            return null;
                        } finally {
                            SecurityContextHolder.clearContext();
                        }
                    }));
                }

                for (Future<?> future : futures) {
                    future.get(5, TimeUnit.SECONDS);
                }

                assertThat(allowed.get()).isEqualTo(maxBuckets);
                assertThat(limited.get()).isEqualTo(users - maxBuckets);
                assertThat(bucketMap(filter)).hasSize(maxBuckets);
                assertThat(reservedBucketCount(filter)).isEqualTo(maxBuckets);
                verify(chain, times(maxBuckets)).doFilter(any(), any());
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentEvictionFreesSlotsWithoutExceedingMaxBuckets() throws Exception {
        int maxBuckets = 3;
        int newUsers = 16;
        ExecutorService executor = Executors.newFixedThreadPool(newUsers + 1);
        try {
            MutableClock clock = new MutableClock(Instant.parse("2026-12-27T10:00:00Z"));
            AvatarUploadRateLimitFilter filter =
                    new AvatarUploadRateLimitFilter(true, 1, 60, maxBuckets, clock);
            FilterChain chain = mock(FilterChain.class);

            for (long userId = 1; userId <= maxBuckets; userId++) {
                authenticate(userId, RoleName.EMPLOYEE);
                MockHttpServletResponse seed = new MockHttpServletResponse();
                filter.doFilter(request("POST", "/api/profile/avatar"), seed, chain);
                assertThat(seed.getStatus()).isEqualTo(HttpStatus.OK.value());
            }
            SecurityContextHolder.clearContext();

            clock.advanceSeconds(60);
            long nowSeconds = clock.instant().getEpochSecond();

            CyclicBarrier barrier = new CyclicBarrier(newUsers + 1);
            AtomicInteger allowed = new AtomicInteger();
            AtomicInteger limited = new AtomicInteger();
            List<Future<?>> futures = new ArrayList<>();

            futures.add(executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                filter.evictExpired(nowSeconds);
                return null;
            }));

            for (long userId = 10; userId < 10 + newUsers; userId++) {
                final long id = userId;
                futures.add(executor.submit(() -> {
                    try {
                        authenticate(id, RoleName.EMPLOYEE);
                        MockHttpServletResponse response = new MockHttpServletResponse();
                        barrier.await(5, TimeUnit.SECONDS);
                        filter.doFilter(request("POST", "/api/profile/avatar"), response, chain);
                        if (response.getStatus() == HttpStatus.OK.value()) {
                            allowed.incrementAndGet();
                        } else if (response.getStatus() == HttpStatus.TOO_MANY_REQUESTS.value()) {
                            assertThat(response.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("60");
                            limited.incrementAndGet();
                        } else {
                            throw new AssertionError("Unexpected status: " + response.getStatus());
                        }
                        return null;
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                }));
            }

            for (Future<?> future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }

            assertThat(allowed.get()).isLessThanOrEqualTo(maxBuckets);
            assertThat(limited.get()).isEqualTo(newUsers - allowed.get());
            assertThat(bucketMap(filter)).hasSize(allowed.get());
            assertThat(reservedBucketCount(filter)).isEqualTo(allowed.get());
            verify(chain, times(maxBuckets + allowed.get())).doFilter(any(), any());

            // After concurrent eviction finishes, no slot reservations are leaked: remaining slots are usable.
            for (int extra = allowed.get(); extra < maxBuckets; extra++) {
                authenticate(100L + extra, RoleName.EMPLOYEE);
                MockHttpServletResponse response = new MockHttpServletResponse();
                filter.doFilter(request("POST", "/api/profile/avatar"), response, chain);
                assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
            }
            assertThat(bucketMap(filter)).hasSize(maxBuckets);
            assertThat(reservedBucketCount(filter)).isEqualTo(maxBuckets);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentRepeatedEvictionDecrementsBucketCountExactlyOnce() throws Exception {
        int evictThreads = 8;
        ExecutorService executor = Executors.newFixedThreadPool(evictThreads);
        try {
            MutableClock clock = new MutableClock(Instant.parse("2026-12-27T10:00:00Z"));
            AvatarUploadRateLimitFilter filter = new AvatarUploadRateLimitFilter(true, 1, 60, 10, clock);
            FilterChain chain = mock(FilterChain.class);

            for (long userId = 1; userId <= 5; userId++) {
                authenticate(userId, RoleName.EMPLOYEE);
                filter.doFilter(request("POST", "/api/profile/avatar"), new MockHttpServletResponse(), chain);
            }
            clock.advanceSeconds(30);
            for (long userId = 6; userId <= 8; userId++) {
                authenticate(userId, RoleName.EMPLOYEE);
                filter.doFilter(request("POST", "/api/profile/avatar"), new MockHttpServletResponse(), chain);
            }
            SecurityContextHolder.clearContext();

            clock.advanceSeconds(30);
            long nowSeconds = clock.instant().getEpochSecond();

            CyclicBarrier barrier = new CyclicBarrier(evictThreads);
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < evictThreads; i++) {
                futures.add(executor.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    filter.evictExpired(nowSeconds);
                    return null;
                }));
            }
            for (Future<?> future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }

            assertThat(bucketMap(filter)).hasSize(3);
            assertThat(reservedBucketCount(filter)).isEqualTo(3);

            // Active buckets remain enforced with exact remaining Retry-After.
            for (long userId = 6; userId <= 8; userId++) {
                authenticate(userId, RoleName.EMPLOYEE);
                MockHttpServletResponse res = new MockHttpServletResponse();
                filter.doFilter(request("POST", "/api/profile/avatar"), res, chain);
                assertThat(res.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
                assertThat(res.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("30");
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, ?> bucketMap(AvatarUploadRateLimitFilter filter) {
        return (Map<String, ?>) ReflectionTestUtils.getField(filter, "buckets");
    }

    private static int reservedBucketCount(AvatarUploadRateLimitFilter filter) {
        AtomicInteger count = (AtomicInteger) ReflectionTestUtils.getField(filter, "bucketCount");
        assertThat(count).isNotNull();
        return count.get();
    }

    private static MockHttpServletRequest request(String method, String path) {
        MockHttpServletRequest req = new MockHttpServletRequest(method, path);
        req.setServletPath(path);
        return req;
    }

    private static void authenticate(Long userId, RoleName roleName) {
        UserEntity user = new UserEntity();
        ReflectionTestUtils.setField(user, "id", userId);
        user.setFullName("Test User");
        user.setEmail("user" + userId + "@worksphere.local");
        user.setPasswordHash("unused");
        user.setRole(new RoleEntity(roleName, roleName.name()));
        user.setActive(true);
        AuthenticatedUser principal = new AuthenticatedUser(user);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private static final class MutableClock extends Clock {
        private volatile Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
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
