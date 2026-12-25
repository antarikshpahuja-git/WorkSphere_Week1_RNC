package com.worksphere.service;

import com.worksphere.repository.PasswordResetTokenRepository;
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
 * Periodically prunes expired and long-used password-reset tokens while leaving
 * active, unused tokens untouched.
 */
@Service
@Profile("!test")
@ConditionalOnProperty(
        name = "app.security.refresh-token.cleanup.enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class PasswordResetTokenCleanupService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetTokenCleanupService.class);

    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final long usedRetentionSeconds;
    private final Clock clock;

    @Autowired
    public PasswordResetTokenCleanupService(
            PasswordResetTokenRepository passwordResetTokenRepository,
            @Value("${app.security.password-reset.cleanup.used-retention-seconds:86400}") long usedRetentionSeconds
    ) {
        this(passwordResetTokenRepository, usedRetentionSeconds, Clock.systemUTC());
    }

    PasswordResetTokenCleanupService(
            PasswordResetTokenRepository passwordResetTokenRepository,
            long usedRetentionSeconds,
            Clock clock
    ) {
        if (usedRetentionSeconds < 0) {
            throw new IllegalArgumentException("Used retention seconds cannot be negative.");
        }
        this.passwordResetTokenRepository = Objects.requireNonNull(
                passwordResetTokenRepository, "passwordResetTokenRepository must not be null"
        );
        this.usedRetentionSeconds = usedRetentionSeconds;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Scheduled(cron = "${app.security.refresh-token.cleanup.cron:0 0 */6 * * *}")
    @Transactional
    public int purgeExpiredAndLongUsedTokens() {
        Instant now = Instant.now(clock);
        Instant usedCutoff = now.minusSeconds(usedRetentionSeconds);
        int deleted = passwordResetTokenRepository.deleteExpiredAndLongUsed(now, usedCutoff);
        if (deleted > 0) {
            log.info("Password reset token cleanup deleted {} expired/long-used token row(s).", deleted);
        }
        return deleted;
    }
}
