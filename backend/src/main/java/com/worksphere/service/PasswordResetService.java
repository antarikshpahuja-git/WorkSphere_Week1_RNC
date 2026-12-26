package com.worksphere.service;

import com.worksphere.entity.PasswordResetTokenEntity;
import com.worksphere.entity.UserEntity;
import com.worksphere.exception.BadRequestException;
import com.worksphere.repository.PasswordResetTokenRepository;
import com.worksphere.repository.RefreshTokenRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.security.TokenHashUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Handles secure forgot-password and single-use password-reset workflows.
 *
 * Security invariants:
 * - Only SHA-256 hex hashes of reset tokens are stored in PostgreSQL.
 * - Forgot-password never reveals whether an email exists or is active.
 * - Email delivery runs outside the DB transaction so Hikari connections are never held during SMTP I/O.
 * - Reset consumes the token under a pessimistic write lock, updates password via the existing
 *   BCryptPasswordEncoder, invalidates all other unused reset tokens, increments token_version,
 *   and revokes all active refresh-token sessions for the user.
 */
@Service
@Profile("!test")
public class PasswordResetService {

    public static final String GENERIC_FORGOT_MESSAGE =
            "If an account with that email exists, password reset instructions have been sent.";

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetEmailService emailService;
    private final TransactionOperations transactionOperations;
    private final TransactionOperations readOnlyTransactionOperations;
    private final long resetTokenTtlSeconds;
    private final Clock clock;

    @Autowired
    public PasswordResetService(
            UserRepository userRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            PasswordResetEmailService emailService,
            PlatformTransactionManager transactionManager,
            @Value("${app.security.password-reset.ttl-seconds:900}") long resetTokenTtlSeconds
    ) {
        this(
                userRepository,
                passwordResetTokenRepository,
                refreshTokenRepository,
                passwordEncoder,
                emailService,
                new TransactionTemplate(transactionManager),
                createReadOnlyTransactionTemplate(transactionManager),
                resetTokenTtlSeconds,
                Clock.systemUTC()
        );
    }

    PasswordResetService(
            UserRepository userRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            PasswordResetEmailService emailService,
            TransactionOperations transactionOperations,
            long resetTokenTtlSeconds,
            Clock clock
    ) {
        this(
                userRepository,
                passwordResetTokenRepository,
                refreshTokenRepository,
                passwordEncoder,
                emailService,
                transactionOperations,
                transactionOperations,
                resetTokenTtlSeconds,
                clock
        );
    }

    private PasswordResetService(
            UserRepository userRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            PasswordResetEmailService emailService,
            TransactionOperations transactionOperations,
            TransactionOperations readOnlyTransactionOperations,
            long resetTokenTtlSeconds,
            Clock clock
    ) {
        if (resetTokenTtlSeconds <= 0) {
            throw new IllegalStateException("Password reset token TTL must be positive.");
        }
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.passwordResetTokenRepository = Objects.requireNonNull(passwordResetTokenRepository, "passwordResetTokenRepository must not be null");
        this.refreshTokenRepository = Objects.requireNonNull(refreshTokenRepository, "refreshTokenRepository must not be null");
        this.passwordEncoder = Objects.requireNonNull(passwordEncoder, "passwordEncoder must not be null");
        this.emailService = Objects.requireNonNull(emailService, "emailService must not be null");
        this.transactionOperations = Objects.requireNonNull(transactionOperations, "transactionOperations must not be null");
        this.readOnlyTransactionOperations = Objects.requireNonNull(readOnlyTransactionOperations, "readOnlyTransactionOperations must not be null");
        this.resetTokenTtlSeconds = resetTokenTtlSeconds;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    private static TransactionTemplate createReadOnlyTransactionTemplate(PlatformTransactionManager transactionManager) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setReadOnly(true);
        return template;
    }

    public String requestPasswordReset(String rawEmail) {
        String normalizedEmail = rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        if (normalizedEmail.isEmpty()) {
            return GENERIC_FORGOT_MESSAGE;
        }

        // Keep the DB write short and commit BEFORE invoking external SMTP delivery
        PendingEmail pending = transactionOperations.execute(status -> {
            Optional<UserEntity> userOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);
            if (userOpt.isEmpty() || !userOpt.get().isActive()) {
                return null;
            }

            UserEntity user = userOpt.get();
            Instant now = Instant.now(clock);

            passwordResetTokenRepository.invalidateAllUnusedForUser(user.getId(), now);

            String rawToken = TokenHashUtil.generateOpaqueToken();
            PasswordResetTokenEntity entity = new PasswordResetTokenEntity();
            entity.setUser(user);
            entity.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
            entity.setExpiresAt(now.plusSeconds(resetTokenTtlSeconds));
            passwordResetTokenRepository.save(entity);

            return new PendingEmail(user.getEmail(), user.getFullName(), rawToken);
        });

        if (pending != null) {
            long expiryMinutes = Math.max(1L, resetTokenTtlSeconds / 60L);
            emailService.sendPasswordResetEmail(
                    pending.email(),
                    pending.fullName(),
                    pending.rawToken(),
                    expiryMinutes
            );
        }

        return GENERIC_FORGOT_MESSAGE;
    }

    /**
     * Read-only preflight check used by the frontend before displaying the reset form.
     * Never consumes or modifies a token and never exposes account details.
     * The reset endpoint still performs authoritative validation under a pessimistic lock.
     */
    public void validateResetToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BadRequestException("This password reset link is invalid.");
        }

        String tokenHash = TokenHashUtil.sha256Hex(rawToken.trim());
        Optional<String> rejection = readOnlyTransactionOperations.execute(status -> {
            Optional<PasswordResetTokenEntity> tokenOpt =
                    passwordResetTokenRepository.findByTokenHashWithUser(tokenHash);
            if (tokenOpt.isEmpty()) {
                return Optional.of("This password reset link is invalid.");
            }

            PasswordResetTokenEntity tokenEntity = tokenOpt.get();
            Instant now = Instant.now(clock);

            if (tokenEntity.isUsed()) {
                return Optional.of("This password reset link has already been used. Please request a new one.");
            }
            if (!tokenEntity.getExpiresAt().isAfter(now)) {
                return Optional.of("This password reset link has expired. Please request a new one.");
            }
            if (!tokenEntity.getUser().isActive()) {
                return Optional.of("This password reset link is invalid.");
            }
            return Optional.empty();
        });

        if (rejection != null && rejection.isPresent()) {
            throw new BadRequestException(rejection.get());
        }
    }

    /**
     * Consumes a reset token atomically under a pessimistic write lock (SELECT ... FOR UPDATE).
     *
     * Rejected expired/inactive tokens are marked used and returned as a rejection outcome
     * so the transaction commits used_at safely without nested REQUIRES_NEW lock contention.
     * BadRequestException is thrown only AFTER that transaction finishes committing.
     * Any unexpected runtime failure during a valid reset still rolls back all changes atomically.
     */
    public void resetPassword(String rawToken, String newPassword) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BadRequestException("This password reset link is invalid.");
        }

        String tokenHash = TokenHashUtil.sha256Hex(rawToken.trim());
        ResetOutcome outcome = transactionOperations.execute(status -> {
            Optional<PasswordResetTokenEntity> tokenOpt =
                    passwordResetTokenRepository.findByTokenHashForUpdate(tokenHash);
            if (tokenOpt.isEmpty()) {
                return ResetOutcome.rejected("This password reset link is invalid.");
            }

            PasswordResetTokenEntity tokenEntity = tokenOpt.get();
            Instant now = Instant.now(clock);

            if (tokenEntity.isUsed()) {
                return ResetOutcome.rejected(
                        "This password reset link has already been used. Please request a new one."
                );
            }
            if (!tokenEntity.getExpiresAt().isAfter(now)) {
                tokenEntity.markUsed(now);
                passwordResetTokenRepository.save(tokenEntity);
                return ResetOutcome.rejected(
                        "This password reset link has expired. Please request a new one."
                );
            }

            UserEntity user = tokenEntity.getUser();
            if (!user.isActive()) {
                tokenEntity.markUsed(now);
                passwordResetTokenRepository.save(tokenEntity);
                return ResetOutcome.rejected("This password reset link is invalid.");
            }

            user.setPasswordHash(passwordEncoder.encode(newPassword));
            user.incrementTokenVersion();
            userRepository.save(user);

            tokenEntity.markUsed(now);
            passwordResetTokenRepository.save(tokenEntity);
            passwordResetTokenRepository.invalidateAllUnusedForUser(user.getId(), now);

            int revokedSessions = refreshTokenRepository.revokeAllForUser(user.getId(), now);
            return ResetOutcome.completed(user.getId(), revokedSessions);
        });

        if (outcome == null) {
            throw new IllegalStateException("Password reset transaction returned no outcome.");
        }
        if (outcome.rejectionMessage() != null) {
            throw new BadRequestException(outcome.rejectionMessage());
        }

        log.info("Password reset completed for userId={}; revoked {} active refresh token row(s).",
                outcome.userId(), outcome.revokedSessions());
    }

    private record PendingEmail(String email, String fullName, String rawToken) {
    }

    private record ResetOutcome(String rejectionMessage, Long userId, int revokedSessions) {
        static ResetOutcome rejected(String message) {
            return new ResetOutcome(message, null, 0);
        }

        static ResetOutcome completed(Long userId, int revokedSessions) {
            return new ResetOutcome(null, userId, revokedSessions);
        }
    }
}
