package com.worksphere.service;

import com.worksphere.dto.AuthResponse;
import com.worksphere.dto.LoginRequest;
import com.worksphere.dto.UserProfileResponse;
import com.worksphere.entity.RefreshTokenEntity;
import com.worksphere.entity.UserEntity;
import com.worksphere.repository.RefreshTokenRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.security.AuthenticatedUser;
import com.worksphere.security.InvalidRefreshTokenException;
import com.worksphere.security.JwtService;
import com.worksphere.security.RefreshTokenReuseException;
import com.worksphere.security.TokenHashUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Core authentication service implementing BCrypt login, HS256 JWT access tokens,
 * SHA-256-hashed opaque refresh tokens with pessimistic-locked rotation, a bounded
 * rotation grace window for aborted rapid reloads, reuse detection, and server-side
 * logout/token-version revocation.
 */
@Service
@Profile("!test")
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int MAX_CHAIN_TRAVERSAL_DEPTH = 100;

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final long refreshTokenTtlSeconds;
    private final long reuseGraceSeconds;
    private final Clock clock;

    @Autowired
    public AuthService(
            AuthenticationManager authenticationManager,
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            JwtService jwtService,
            @Value("${app.security.refresh-token.ttl-seconds:604800}") long refreshTokenTtlSeconds,
            @Value("${app.security.refresh-token.reuse-grace-seconds:5}") long reuseGraceSeconds
    ) {
        this(
                authenticationManager,
                userRepository,
                refreshTokenRepository,
                jwtService,
                refreshTokenTtlSeconds,
                reuseGraceSeconds,
                Clock.systemUTC()
        );
    }

    AuthService(
            AuthenticationManager authenticationManager,
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            JwtService jwtService,
            long refreshTokenTtlSeconds,
            long reuseGraceSeconds,
            Clock clock
    ) {
        if (reuseGraceSeconds < 0) {
            throw new IllegalStateException("Refresh token reuse grace window cannot be negative.");
        }
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
        this.refreshTokenTtlSeconds = refreshTokenTtlSeconds;
        this.reuseGraceSeconds = reuseGraceSeconds;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Transactional
    public IssuedSession login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
        );

        AuthenticatedUser principal = (AuthenticatedUser) authentication.getPrincipal();
        UserEntity user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password."));

        if (!user.isActive()) {
            throw new BadCredentialsException("Invalid email or password.");
        }

        String rawRefreshToken = createAndStoreRefreshToken(user, UUID.randomUUID());
        AuthenticatedUser freshPrincipal = new AuthenticatedUser(user);
        String accessToken = jwtService.generateAccessToken(freshPrincipal);

        AuthResponse response = AuthResponse.bearer(
                accessToken,
                jwtService.getAccessTokenTtlSeconds(),
                UserProfileResponse.from(user)
        );
        return new IssuedSession(response, rawRefreshToken);
    }

    /**
     * Atomically rotates a refresh token using row-level pessimistic write locks.
     * Supports a strictly bounded grace window (default 5s) when a just-rotated token is
     * replayed because a rapid reload aborted the previous response before Set-Cookie applied.
     * IMPORTANT: noRollbackFor ensures family revocation and token_version bump commit
     * to PostgreSQL even when RefreshTokenReuseException is thrown.
     */
    @Transactional(noRollbackFor = RefreshTokenReuseException.class)
    public IssuedSession refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new InvalidRefreshTokenException("Refresh token is missing.");
        }

        String tokenHash = TokenHashUtil.sha256Hex(rawRefreshToken);
        RefreshTokenEntity current = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new InvalidRefreshTokenException("Invalid refresh token."));

        Instant now = Instant.now(clock);
        UserEntity user = current.getUser();

        if (current.isRevoked()) {
            RefreshTokenEntity graceLeaf = resolveEligibleGraceLeaf(current, user, now);
            if (graceLeaf == null) {
                revokeFamilyAsReuse(current.getFamilyId(), user, now);
            }
            log.debug("Recovered refresh rotation within {}s grace window for userId={}", reuseGraceSeconds, user.getId());
            return rotateFromActiveToken(graceLeaf, user, now);
        }

        if (!current.getExpiresAt().isAfter(now)) {
            current.revoke(now);
            refreshTokenRepository.save(current);
            throw new InvalidRefreshTokenException("Refresh token has expired.");
        }

        if (!user.isActive()) {
            refreshTokenRepository.revokeFamily(current.getFamilyId(), now);
            user.incrementTokenVersion();
            userRepository.save(user);
            throw new InvalidRefreshTokenException("Account is inactive.");
        }

        return rotateFromActiveToken(current, user, now);
    }

    /**
     * Returns the single locked active leaf token of the family when a revoked token qualifies
     * for bounded grace recovery; otherwise returns null so strict reuse revocation executes.
     */
    private RefreshTokenEntity resolveEligibleGraceLeaf(RefreshTokenEntity revokedToken, UserEntity user, Instant now) {
        if (reuseGraceSeconds <= 0) {
            return null;
        }
        if (!user.isActive()) {
            return null;
        }
        if (revokedToken.getReplacedBy() == null || revokedToken.getRevokedAt() == null) {
            return null;
        }

        Duration elapsed = Duration.between(revokedToken.getRevokedAt(), now);
        if (elapsed.isNegative() || elapsed.compareTo(Duration.ofSeconds(reuseGraceSeconds)) > 0) {
            return null;
        }

        // Lock all active rows in the family to serialize concurrent grace recoveries
        // and guarantee we never leave multiple active chain leaves.
        List<RefreshTokenEntity> activeLeaves = refreshTokenRepository.findActiveByFamilyIdForUpdate(
                revokedToken.getFamilyId()
        );
        if (activeLeaves.size() != 1) {
            return null;
        }

        RefreshTokenEntity activeLeaf = activeLeaves.get(0);
        if (activeLeaf.isRevoked() || !activeLeaf.getExpiresAt().isAfter(now)) {
            return null;
        }

        if (!chainReachesTarget(revokedToken, activeLeaf)) {
            return null;
        }

        return activeLeaf;
    }

    /**
     * Verifies the revoked token's forward replaced_by chain strictly connects to the
     * single active family leaf without cycles or unbounded traversal.
     */
    private boolean chainReachesTarget(RefreshTokenEntity start, RefreshTokenEntity target) {
        Long targetId = target.getId();
        if (targetId == null) {
            return false;
        }
        Set<Long> visited = new HashSet<>();
        RefreshTokenEntity cursor = start;

        for (int depth = 0; depth < MAX_CHAIN_TRAVERSAL_DEPTH && cursor != null; depth++) {
            Long cursorId = cursor.getId();
            if (cursorId != null && !visited.add(cursorId)) {
                return false;
            }
            RefreshTokenEntity next = cursor.getReplacedBy();
            if (next == null) {
                return false;
            }
            if (targetId.equals(next.getId())) {
                return true;
            }
            cursor = next;
        }
        return false;
    }

    private IssuedSession rotateFromActiveToken(RefreshTokenEntity activeToken, UserEntity user, Instant now) {
        String newRawRefreshToken = TokenHashUtil.generateOpaqueToken();
        RefreshTokenEntity replacement = new RefreshTokenEntity();
        replacement.setUser(user);
        replacement.setFamilyId(activeToken.getFamilyId());
        replacement.setTokenHash(TokenHashUtil.sha256Hex(newRawRefreshToken));
        replacement.setExpiresAt(now.plusSeconds(refreshTokenTtlSeconds));
        replacement = refreshTokenRepository.save(replacement);

        activeToken.revoke(now);
        activeToken.setReplacedBy(replacement);
        refreshTokenRepository.save(activeToken);

        AuthenticatedUser principal = new AuthenticatedUser(user);
        String accessToken = jwtService.generateAccessToken(principal);

        AuthResponse response = AuthResponse.bearer(
                accessToken,
                jwtService.getAccessTokenTtlSeconds(),
                UserProfileResponse.from(user)
        );
        return new IssuedSession(response, newRawRefreshToken);
    }

    private void revokeFamilyAsReuse(UUID familyId, UserEntity user, Instant now) {
        int revokedCount = refreshTokenRepository.revokeFamily(familyId, now);
        user.incrementTokenVersion();
        userRepository.save(user);
        log.warn("Refresh token reuse detected for userId={}; revoked {} token(s) in family and incremented token_version.",
                user.getId(), revokedCount);
        throw new RefreshTokenReuseException("Refresh token reuse detected. Session revoked.");
    }

    /**
     * Revokes the current refresh token family (if cookie provided) and increments
     * the user's token_version so any active access JWTs are rejected immediately.
     */
    @Transactional
    public void logout(String rawRefreshToken, AuthenticatedUser authenticatedUser) {
        Instant now = Instant.now(clock);
        UserEntity user = null;

        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String tokenHash = TokenHashUtil.sha256Hex(rawRefreshToken);
            RefreshTokenEntity token = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                    .orElse(null);
            if (token != null) {
                refreshTokenRepository.revokeFamily(token.getFamilyId(), now);
                user = token.getUser();
            }
        }

        if (user == null && authenticatedUser != null) {
            user = userRepository.findById(authenticatedUser.getId()).orElse(null);
        }

        if (user != null) {
            refreshTokenRepository.revokeAllForUser(user.getId(), now);
            user.incrementTokenVersion();
            userRepository.save(user);
        }
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentUserProfile(Long userId) {
        UserEntity user = userRepository.findById(userId)
                .filter(UserEntity::isActive)
                .orElseThrow(() -> new BadCredentialsException("Authentication required."));
        return UserProfileResponse.from(user);
    }

    private String createAndStoreRefreshToken(UserEntity user, UUID familyId) {
        String rawToken = TokenHashUtil.generateOpaqueToken();
        RefreshTokenEntity entity = new RefreshTokenEntity();
        entity.setUser(user);
        entity.setFamilyId(familyId);
        entity.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        entity.setExpiresAt(Instant.now(clock).plusSeconds(refreshTokenTtlSeconds));
        refreshTokenRepository.save(entity);
        return rawToken;
    }

    public long getRefreshTokenTtlSeconds() {
        return refreshTokenTtlSeconds;
    }

    public record IssuedSession(AuthResponse authResponse, String rawRefreshToken) {
    }
}
