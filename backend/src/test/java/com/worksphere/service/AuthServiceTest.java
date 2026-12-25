package com.worksphere.service;

import com.worksphere.entity.RefreshTokenEntity;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.repository.RefreshTokenRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.security.JwtService;
import com.worksphere.security.RefreshTokenReuseException;
import com.worksphere.security.TokenHashUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Deterministic unit tests for refresh-token rotation grace window, reuse detection,
 * logout/deactivation revocation, and chain-leaf safety using an injectable Clock.
 */
class AuthServiceTest {

    private static final long REFRESH_TTL_SECONDS = 604800L;
    private static final long GRACE_SECONDS = 5L;

    private MutableClock clock;
    private UserRepository userRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private AuthService authService;

    private UserEntity user;
    private UUID familyId;
    private List<RefreshTokenEntity> store;
    private AtomicLong idSeq;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-25T10:00:00Z"));
        userRepository = mock(UserRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);

        byte[] keyBytes = new byte[32];
        for (int i = 0; i < keyBytes.length; i++) {
            keyBytes[i] = (byte) (i + 1);
        }
        String base64Secret = Base64.getEncoder().encodeToString(keyBytes);
        JwtService jwtService = new JwtService(base64Secret, "worksphere-api", 900L);

        authService = new AuthService(
                mock(AuthenticationManager.class),
                userRepository,
                refreshTokenRepository,
                jwtService,
                REFRESH_TTL_SECONDS,
                GRACE_SECONDS,
                clock
        );

        user = new UserEntity();
        ReflectionTestUtils.setField(user, "id", 1L);
        user.setFullName("Test User");
        user.setEmail("test@worksphere.local");
        user.setPasswordHash("$2a$12$hidden");
        user.setRole(new RoleEntity(RoleName.MANAGER, "Manager"));
        user.setActive(true);
        user.setTokenVersion(0);

        familyId = UUID.randomUUID();
        store = new ArrayList<>();
        idSeq = new AtomicLong(10L);

        when(refreshTokenRepository.save(any(RefreshTokenEntity.class))).thenAnswer(inv -> {
            RefreshTokenEntity entity = inv.getArgument(0);
            if (entity.getId() == null) {
                ReflectionTestUtils.setField(entity, "id", idSeq.incrementAndGet());
                store.add(entity);
            }
            return entity;
        });

        when(refreshTokenRepository.findByTokenHashForUpdate(anyString())).thenAnswer(inv -> {
            String hash = inv.getArgument(0);
            return store.stream().filter(t -> hash.equals(t.getTokenHash())).findFirst();
        });

        when(refreshTokenRepository.findActiveByFamilyIdForUpdate(familyId)).thenAnswer(inv ->
                store.stream()
                        .filter(t -> familyId.equals(t.getFamilyId()) && !t.isRevoked())
                        .toList()
        );

        when(refreshTokenRepository.revokeFamily(eq(familyId), any(Instant.class))).thenAnswer(inv -> {
            Instant when = inv.getArgument(1);
            int count = 0;
            for (RefreshTokenEntity t : store) {
                if (familyId.equals(t.getFamilyId()) && !t.isRevoked()) {
                    t.revoke(when);
                    count++;
                }
            }
            return count;
        });

        when(refreshTokenRepository.revokeAllForUser(eq(1L), any(Instant.class))).thenAnswer(inv -> {
            Instant when = inv.getArgument(1);
            int count = 0;
            for (RefreshTokenEntity t : store) {
                if (!t.isRevoked()) {
                    t.revoke(when);
                    count++;
                }
            }
            return count;
        });

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private String seedInitialActiveToken() {
        String raw = TokenHashUtil.generateOpaqueToken();
        RefreshTokenEntity entity = new RefreshTokenEntity();
        ReflectionTestUtils.setField(entity, "id", idSeq.incrementAndGet());
        entity.setUser(user);
        entity.setFamilyId(familyId);
        entity.setTokenHash(TokenHashUtil.sha256Hex(raw));
        entity.setExpiresAt(clock.instant().plusSeconds(REFRESH_TTL_SECONDS));
        store.add(entity);
        return raw;
    }

    @Test
    void repeatedOldTokenReplayWithinGraceWindowTracksSingleActiveLeaf() {
        String t0 = seedInitialActiveToken();

        // Normal rotation: T0 -> T1 at t=0
        AuthService.IssuedSession s1 = authService.refresh(t0);
        String t1 = s1.rawRefreshToken();
        assertThat(t1).isNotEqualTo(t0);
        assertThat(activeTokens()).hasSize(1);
        assertThat(user.getTokenVersion()).isZero();

        // Replay T0 at t=+1s (simulates aborted response): rotates active leaf T1 -> T2
        clock.advanceMillis(1000);
        AuthService.IssuedSession s2 = authService.refresh(t0);
        String t2 = s2.rawRefreshToken();
        assertThat(t2).isNotEqualTo(t1).isNotEqualTo(t0);
        assertThat(activeTokens()).hasSize(1);
        assertThat(activeTokens().get(0).getTokenHash()).isEqualTo(TokenHashUtil.sha256Hex(t2));
        assertThat(user.getTokenVersion()).isZero();

        // Replay T0 again at t=+4.9s (still inside 5s grace): rotates active leaf T2 -> T3
        clock.advanceMillis(3900);
        AuthService.IssuedSession s3 = authService.refresh(t0);
        String t3 = s3.rawRefreshToken();
        assertThat(t3).isNotEqualTo(t2);
        assertThat(activeTokens()).hasSize(1);
        assertThat(activeTokens().get(0).getTokenHash()).isEqualTo(TokenHashUtil.sha256Hex(t3));
        assertThat(user.getTokenVersion()).isZero();

        // Verify no plaintext refresh tokens were persisted anywhere
        assertThat(store)
                .extracting(RefreshTokenEntity::getTokenHash)
                .doesNotContain(t0, t1, t2, t3)
                .allMatch(h -> h.length() == 64);

        verify(refreshTokenRepository, never()).revokeFamily(any(), any());
    }

    @Test
    void replayAfterGraceWindowExpiresRevokesFamilyAndBumpsTokenVersion() {
        String t0 = seedInitialActiveToken();
        AuthService.IssuedSession s1 = authService.refresh(t0);
        String t1 = s1.rawRefreshToken();

        // Advance past 5-second grace window (5001 ms)
        clock.advanceMillis(5001);

        assertThatThrownBy(() -> authService.refresh(t0))
                .isInstanceOf(RefreshTokenReuseException.class);

        assertThat(activeTokens()).isEmpty();
        assertThat(user.getTokenVersion()).isEqualTo(1);

        // Even the newer T1 is now revoked
        assertThatThrownBy(() -> authService.refresh(t1))
                .isInstanceOf(RefreshTokenReuseException.class);
    }

    @Test
    void logoutFollowedByImmediateReplayIsRejectedWithinGraceWindow() {
        String t0 = seedInitialActiveToken();
        AuthService.IssuedSession s1 = authService.refresh(t0);
        String t1 = s1.rawRefreshToken();

        // Logout immediately at t=0ms
        authService.logout(t1, null);
        assertThat(activeTokens()).isEmpty();
        assertThat(user.getTokenVersion()).isEqualTo(1);

        // Both old T0 and latest T1 must fail immediately even at +0ms
        assertThatThrownBy(() -> authService.refresh(t0))
                .isInstanceOf(RefreshTokenReuseException.class);
        assertThatThrownBy(() -> authService.refresh(t1))
                .isInstanceOf(RefreshTokenReuseException.class);
    }

    @Test
    void deactivatedUserReplayWithinGraceWindowIsRejectedAndRevokesFamily() {
        String t0 = seedInitialActiveToken();
        authService.refresh(t0);

        user.setActive(false);
        clock.advanceMillis(1000);

        assertThatThrownBy(() -> authService.refresh(t0))
                .isInstanceOf(RefreshTokenReuseException.class);

        assertThat(activeTokens()).isEmpty();
        assertThat(user.getTokenVersion()).isEqualTo(1);
    }

    @Test
    void multipleActiveLeavesFailClosedAndRevokeFamily() {
        String t0 = seedInitialActiveToken();
        authService.refresh(t0);

        // Simulate corrupted DB state with a second active leaf in the same family
        seedInitialActiveToken();
        assertThat(activeTokens()).hasSize(2);

        clock.advanceMillis(500);
        assertThatThrownBy(() -> authService.refresh(t0))
                .isInstanceOf(RefreshTokenReuseException.class);

        assertThat(activeTokens()).isEmpty();
        assertThat(user.getTokenVersion()).isEqualTo(1);
    }

    @Test
    void expiredActiveLeafRejectsGraceRecovery() {
        String t0 = seedInitialActiveToken();
        authService.refresh(t0);

        // Force replacement leaf to be expired while T0 is still within grace window
        activeTokens().get(0).setExpiresAt(clock.instant().minusSeconds(1));
        clock.advanceMillis(500);

        assertThatThrownBy(() -> authService.refresh(t0))
                .isInstanceOf(RefreshTokenReuseException.class);

        assertThat(activeTokens()).isEmpty();
        assertThat(user.getTokenVersion()).isEqualTo(1);
    }

    @Test
    void brokenChainNotReachingActiveLeafRejectsGraceRecovery() {
        String t0 = seedInitialActiveToken();
        authService.refresh(t0);

        // Sever replaced_by link on T0
        store.stream()
                .filter(t -> TokenHashUtil.sha256Hex(t0).equals(t.getTokenHash()))
                .findFirst()
                .orElseThrow()
                .setReplacedBy(null);

        clock.advanceMillis(500);
        assertThatThrownBy(() -> authService.refresh(t0))
                .isInstanceOf(RefreshTokenReuseException.class);

        assertThat(activeTokens()).isEmpty();
        assertThat(user.getTokenVersion()).isEqualTo(1);
    }

    @Test
    void negativeElapsedClockSkewRejectsGraceRecovery() {
        String t0 = seedInitialActiveToken();
        authService.refresh(t0);

        // Simulate clock moving backwards
        clock.advanceMillis(-100);
        assertThatThrownBy(() -> authService.refresh(t0))
                .isInstanceOf(RefreshTokenReuseException.class);

        assertThat(activeTokens()).isEmpty();
        assertThat(user.getTokenVersion()).isEqualTo(1);
    }

    @Test
    void zeroGraceWindowImmediatelyRevokesOnReplay() {
        byte[] keyBytes = new byte[32];
        for (int i = 0; i < keyBytes.length; i++) {
            keyBytes[i] = (byte) (i + 1);
        }
        AuthService strictService = new AuthService(
                mock(AuthenticationManager.class),
                userRepository,
                refreshTokenRepository,
                new JwtService(Base64.getEncoder().encodeToString(keyBytes), "worksphere-api", 900L),
                REFRESH_TTL_SECONDS,
                0L,
                clock
        );

        String t0 = seedInitialActiveToken();
        strictService.refresh(t0);

        assertThatThrownBy(() -> strictService.refresh(t0))
                .isInstanceOf(RefreshTokenReuseException.class);

        assertThat(activeTokens()).isEmpty();
        assertThat(user.getTokenVersion()).isEqualTo(1);
    }

    private List<RefreshTokenEntity> activeTokens() {
        return store.stream().filter(t -> !t.isRevoked()).toList();
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advanceMillis(long millis) {
            this.current = this.current.plusMillis(millis);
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
            return current;
        }
    }
}
