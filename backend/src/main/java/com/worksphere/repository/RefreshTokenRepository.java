package com.worksphere.repository;

import com.worksphere.entity.RefreshTokenEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, Long> {

    Optional<RefreshTokenEntity> findByTokenHash(String tokenHash);

    /**
     * Acquires a row-level pessimistic write lock (SELECT ... FOR UPDATE) so concurrent
     * refresh requests presenting the same token cannot mint duplicate valid chains.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RefreshTokenEntity r JOIN FETCH r.user u JOIN FETCH u.role WHERE r.tokenHash = :tokenHash")
    Optional<RefreshTokenEntity> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    List<RefreshTokenEntity> findAllByFamilyId(UUID familyId);

    /**
     * Locks and returns currently active (non-revoked) tokens in a family so concurrent
     * grace-window recoveries serialize cleanly and never produce multiple active leaves.
     * Contains no nullable outer joins for PostgreSQL FOR UPDATE safety.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RefreshTokenEntity r " +
            "WHERE r.familyId = :familyId AND r.revoked = false " +
            "ORDER BY r.id DESC")
    List<RefreshTokenEntity> findActiveByFamilyIdForUpdate(@Param("familyId") UUID familyId);

    @Modifying
    @Query("UPDATE RefreshTokenEntity r SET r.revoked = true, r.revokedAt = :now " +
            "WHERE r.familyId = :familyId AND r.revoked = false")
    int revokeFamily(@Param("familyId") UUID familyId, @Param("now") Instant now);

    @Modifying
    @Query("UPDATE RefreshTokenEntity r SET r.revoked = true, r.revokedAt = :now " +
            "WHERE r.user.id = :userId AND r.revoked = false")
    int revokeAllForUser(@Param("userId") Long userId, @Param("now") Instant now);

    /**
     * Deletes only expired refresh tokens (leveraging idx_refresh_tokens_expires_at)
     * and tokens revoked strictly before revokedCutoff. Active, unexpired tokens are
     * never deleted by this query.
     */
    @Modifying
    @Query("DELETE FROM RefreshTokenEntity r " +
            "WHERE r.expiresAt < :now " +
            "OR (r.revoked = true AND r.revokedAt IS NOT NULL AND r.revokedAt < :revokedCutoff)")
    int deleteExpiredAndLongRevoked(@Param("now") Instant now, @Param("revokedCutoff") Instant revokedCutoff);
}
