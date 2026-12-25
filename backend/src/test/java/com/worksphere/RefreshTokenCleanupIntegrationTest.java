package com.worksphere;

import com.worksphere.entity.RefreshTokenEntity;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.repository.RefreshTokenRepository;
import com.worksphere.repository.RoleRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.security.TokenHashUtil;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies RefreshTokenRepository.deleteExpiredAndLongRevoked(...) directly against
 * real PostgreSQL using synthetic records only.
 *
 * Every test method runs inside a transaction that rolls back automatically on exit,
 * so no synthetic or pre-existing database records are permanently altered.
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class RefreshTokenCleanupIntegrationTest {

    private static final long RETENTION_SECONDS = 86400L;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private EntityManager entityManager;

    private UserEntity createSyntheticUser(String label) {
        RoleEntity employeeRole = roleRepository.findByName(RoleName.EMPLOYEE).orElseThrow();
        UserEntity user = new UserEntity();
        user.setFullName("Cleanup IT " + label);
        user.setEmail("cleanup.it." + label + "." + UUID.randomUUID() + "@worksphere.local");
        user.setPasswordHash("non-plaintext-placeholder-hash");
        user.setRole(employeeRole);
        user.setActive(true);
        user.setTokenVersion(0);
        return userRepository.saveAndFlush(user);
    }

    private RefreshTokenEntity createSyntheticToken(
            UserEntity user,
            UUID familyId,
            Instant expiresAt,
            boolean revoked,
            Instant revokedAt,
            RefreshTokenEntity replacedBy
    ) {
        RefreshTokenEntity token = new RefreshTokenEntity();
        token.setUser(user);
        token.setFamilyId(familyId);
        token.setTokenHash(TokenHashUtil.sha256Hex("cleanup-it-" + UUID.randomUUID()));
        token.setExpiresAt(expiresAt);
        token.setRevoked(revoked);
        token.setRevokedAt(revokedAt);
        token.setReplacedBy(replacedBy);
        return refreshTokenRepository.saveAndFlush(token);
    }

    @Test
    void deleteExpiredAndLongRevokedDeletesOnlyEligibleRowsAndPreservesActiveAndRecent() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant revokedCutoff = now.minusSeconds(RETENTION_SECONDS);

        UserEntity user = createSyntheticUser("primary");
        UserEntity otherUser = createSyntheticUser("other");
        UUID familyId = UUID.randomUUID();
        UUID otherFamilyId = UUID.randomUUID();

        // Eligible for deletion
        RefreshTokenEntity expiredActive = createSyntheticToken(
                user, familyId, now.minusSeconds(60), false, null, null
        );
        RefreshTokenEntity expiredRevoked = createSyntheticToken(
                user, familyId, now.minusSeconds(5), true, now.minusSeconds(10), null
        );
        RefreshTokenEntity longRevokedUnexpired = createSyntheticToken(
                user, familyId, now.plusSeconds(7 * RETENTION_SECONDS),
                true, revokedCutoff.minusSeconds(60), null
        );

        // Must be preserved
        RefreshTokenEntity activeUnexpired = createSyntheticToken(
                user, familyId, now.plusSeconds(7 * RETENTION_SECONDS), false, null, null
        );
        RefreshTokenEntity recentlyRevokedInWindow = createSyntheticToken(
                user, familyId, now.plusSeconds(7 * RETENTION_SECONDS),
                true, now.minusSeconds(3), activeUnexpired
        );
        RefreshTokenEntity revokedWithoutTimestamp = createSyntheticToken(
                user, familyId, now.plusSeconds(7 * RETENTION_SECONDS),
                true, null, null
        );
        RefreshTokenEntity otherUsersActive = createSyntheticToken(
                otherUser, otherFamilyId, now.plusSeconds(7 * RETENTION_SECONDS),
                false, null, null
        );

        Long expiredActiveId = expiredActive.getId();
        Long expiredRevokedId = expiredRevoked.getId();
        Long longRevokedId = longRevokedUnexpired.getId();
        Long activeUnexpiredId = activeUnexpired.getId();
        Long recentlyRevokedId = recentlyRevokedInWindow.getId();
        Long revokedNoTsId = revokedWithoutTimestamp.getId();
        Long otherUsersActiveId = otherUsersActive.getId();

        entityManager.flush();

        int deleted = refreshTokenRepository.deleteExpiredAndLongRevoked(now, revokedCutoff);

        // Use >= 3 so pre-existing expired rows (rolled back after test) never cause false failures
        assertThat(deleted).isGreaterThanOrEqualTo(3);

        // Clear L1 cache so assertions read the actual post-DELETE state from PostgreSQL
        entityManager.clear();

        assertThat(refreshTokenRepository.findById(expiredActiveId)).isEmpty();
        assertThat(refreshTokenRepository.findById(expiredRevokedId)).isEmpty();
        assertThat(refreshTokenRepository.findById(longRevokedId)).isEmpty();

        assertThat(refreshTokenRepository.findById(activeUnexpiredId)).isPresent();
        assertThat(refreshTokenRepository.findById(revokedNoTsId)).isPresent();
        assertThat(refreshTokenRepository.findById(otherUsersActiveId)).isPresent();

        RefreshTokenEntity reloadedRecent = refreshTokenRepository.findById(recentlyRevokedId).orElseThrow();
        assertThat(reloadedRecent.isRevoked()).isTrue();
        assertThat(reloadedRecent.getReplacedBy()).isNotNull();
        assertThat(reloadedRecent.getReplacedBy().getId()).isEqualTo(activeUnexpiredId);
    }

    @Test
    void deletingLongRevokedAncestorPreservesGraceWindowChainToActiveLeaf() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant revokedCutoff = now.minusSeconds(RETENTION_SECONDS);

        UserEntity user = createSyntheticUser("chain");
        UUID familyId = UUID.randomUUID();

        RefreshTokenEntity activeLeaf = createSyntheticToken(
                user, familyId, now.plusSeconds(7 * RETENTION_SECONDS), false, null, null
        );
        RefreshTokenEntity recentParent = createSyntheticToken(
                user, familyId, now.plusSeconds(7 * RETENTION_SECONDS),
                true, now.minusSeconds(2), activeLeaf
        );
        RefreshTokenEntity oldGrandparent = createSyntheticToken(
                user, familyId, now.plusSeconds(7 * RETENTION_SECONDS),
                true, revokedCutoff.minusSeconds(120), recentParent
        );

        Long leafId = activeLeaf.getId();
        Long parentId = recentParent.getId();
        Long grandparentId = oldGrandparent.getId();

        entityManager.flush();

        int deleted = refreshTokenRepository.deleteExpiredAndLongRevoked(now, revokedCutoff);
        assertThat(deleted).isGreaterThanOrEqualTo(1);

        entityManager.clear();

        assertThat(refreshTokenRepository.findById(grandparentId)).isEmpty();
        assertThat(refreshTokenRepository.findById(leafId)).isPresent();

        RefreshTokenEntity reloadedParent = refreshTokenRepository.findById(parentId).orElseThrow();
        assertThat(reloadedParent.getReplacedBy()).isNotNull();
        assertThat(reloadedParent.getReplacedBy().getId()).isEqualTo(leafId);
    }

    @Test
    void exactCutoffBoundariesUseStrictLessThanSemantics() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant revokedCutoff = now.minusSeconds(RETENTION_SECONDS);

        UserEntity user = createSyntheticUser("boundary");
        UUID familyId = UUID.randomUUID();

        RefreshTokenEntity expiringExactlyNow = createSyntheticToken(
                user, familyId, now, false, null, null
        );
        RefreshTokenEntity revokedExactlyAtCutoff = createSyntheticToken(
                user, familyId, now.plusSeconds(7 * RETENTION_SECONDS),
                true, revokedCutoff, null
        );
        RefreshTokenEntity revokedOneSecondBeforeCutoff = createSyntheticToken(
                user, familyId, now.plusSeconds(7 * RETENTION_SECONDS),
                true, revokedCutoff.minusSeconds(1), null
        );

        Long expiringNowId = expiringExactlyNow.getId();
        Long atCutoffId = revokedExactlyAtCutoff.getId();
        Long beforeCutoffId = revokedOneSecondBeforeCutoff.getId();

        entityManager.flush();

        int deleted = refreshTokenRepository.deleteExpiredAndLongRevoked(now, revokedCutoff);
        assertThat(deleted).isGreaterThanOrEqualTo(1);

        entityManager.clear();

        assertThat(refreshTokenRepository.findById(expiringNowId)).isPresent();
        assertThat(refreshTokenRepository.findById(atCutoffId)).isPresent();
        assertThat(refreshTokenRepository.findById(beforeCutoffId)).isEmpty();
    }
}
