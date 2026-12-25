package com.worksphere.service;

import com.worksphere.repository.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

/**
 * Periodically prunes expired and long-revoked refresh tokens so the refresh_tokens
 * table does not grow indefinitely while preserving active tokens and recently rotated
 * tokens needed for grace-window recovery and reuse detection.
 */
@Service
@Profile("!test")
@ConditionalOnProperty(
        name = "app.security.refresh-token.cleanup.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class RefreshTokenCleanupService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenCleanupService.class);

    private final RefreshTokenRepository refreshTokenRepository;
    private final long effectiveRevokedRetentionSeconds;
    private final Clock clock;

    @Autowired
    public RefreshTokenCleanupService(
            RefreshTokenRepository refreshTokenRepository,
            @Value("${app.security.refresh-token.cleanup.revoked-retention-seconds:86400}") long revokedRetentionSeconds,
            @Value("${app.security.refresh-token.reuse-grace-seconds:5}") long reuseGraceSeconds
    ) {
        this(refreshTokenRepository, revokedRetentionSeconds, reuseGraceSeconds, Clock.systemUTC());
    }

    RefreshTokenCleanupService(
            RefreshTokenRepository refreshTokenRepository,
            long revokedRetentionSeconds,
            long reuseGraceSeconds,
            Clock clock
    ) {
        if (revokedRetentionSeconds < 0 || reuseGraceSeconds < 0) {
            throw new IllegalArgumentException("Retention and grace window values cannot be negative.");
        }
        this.refreshTokenRepository = Objects.requireNonNull(refreshTokenRepository, "refreshTokenRepository must not be null");
        // Never purge revoked tokens while they could still be within the rotation grace window
        this.effectiveRevokedRetentionSeconds = Math.max(revokedRetentionSeconds, reuseGraceSeconds);
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Scheduled(cron = "${app.security.refresh-token.cleanup.cron:0 0 */6 * * *}")
    @Transactional
    public int purgeExpiredAndLongRevokedTokens() {
        Instant now = Instant.now(clock);
        Instant revokedCutoff = now.minusSeconds(effectiveRevokedRetentionSeconds);
        int deleted = refreshTokenRepository.deleteExpiredAndLongRevoked(now, revokedCutoff);
        if (deleted > 0) {
            log.info("Refresh token cleanup deleted {} expired/long-revoked token row(s).", deleted);
        }
        return deleted;
    }

    long getEffectiveRevokedRetentionSeconds() {
        return effectiveRevokedRetentionSeconds;
    }
}
