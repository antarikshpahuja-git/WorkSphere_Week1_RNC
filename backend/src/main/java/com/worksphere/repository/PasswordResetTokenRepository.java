package com.worksphere.repository;

import com.worksphere.entity.PasswordResetTokenEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetTokenEntity, Long> {

    Optional<PasswordResetTokenEntity> findByTokenHash(String tokenHash);

    @Query("SELECT p FROM PasswordResetTokenEntity p JOIN FETCH p.user u WHERE p.tokenHash = :tokenHash")
    Optional<PasswordResetTokenEntity> findByTokenHashWithUser(@Param("tokenHash") String tokenHash);

    /**
     * Acquires a row-level pessimistic write lock (SELECT ... FOR UPDATE) so concurrent
     * reset requests presenting the same token cannot both succeed.
     * Both user and role are non-nullable associations (inner joins), safe for PostgreSQL FOR UPDATE.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PasswordResetTokenEntity p JOIN FETCH p.user u JOIN FETCH u.role WHERE p.tokenHash = :tokenHash")
    Optional<PasswordResetTokenEntity> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    @Modifying
    @Query("UPDATE PasswordResetTokenEntity p SET p.usedAt = :now " +
            "WHERE p.user.id = :userId AND p.usedAt IS NULL")
    int invalidateAllUnusedForUser(@Param("userId") Long userId, @Param("now") Instant now);

    /**
     * Deletes only expired tokens (using idx_password_reset_tokens_expires_at) and
     * tokens already marked used strictly before usedCutoff. Active, unused tokens
     * are never deleted by this query.
     */
    @Modifying
    @Query("DELETE FROM PasswordResetTokenEntity p " +
            "WHERE p.expiresAt < :now " +
            "OR (p.usedAt IS NOT NULL AND p.usedAt < :usedCutoff)")
    int deleteExpiredAndLongUsed(@Param("now") Instant now, @Param("usedCutoff") Instant usedCutoff);
}
