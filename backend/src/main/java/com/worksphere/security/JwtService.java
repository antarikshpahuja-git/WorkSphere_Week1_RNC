package com.worksphere.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.worksphere.entity.RoleName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/**
 * Signs and verifies short-lived HS256 JWT access tokens using Nimbus JOSE+JWT.
 */
@Service
public class JwtService {

    private static final int MIN_SECRET_BYTES = 32;

    private final byte[] signingKey;
    private final String issuer;
    private final long accessTokenTtlSeconds;
    private final Clock clock;

    @Autowired
    public JwtService(
            @Value("${app.security.jwt.secret}") String base64Secret,
            @Value("${app.security.jwt.issuer:worksphere-api}") String issuer,
            @Value("${app.security.jwt.access-token-ttl-seconds:900}") long accessTokenTtlSeconds
    ) {
        this(base64Secret, issuer, accessTokenTtlSeconds, Clock.systemUTC());
    }

    JwtService(String base64Secret, String issuer, long accessTokenTtlSeconds, Clock clock) {
        if (base64Secret == null || base64Secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET environment variable must be set.");
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(base64Secret.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("JWT_SECRET must be valid Base64-encoded bytes.", ex);
        }
        if (decoded.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET must decode to at least 32 bytes (256 bits).");
        }
        if (accessTokenTtlSeconds <= 0) {
            throw new IllegalStateException("Access token TTL must be positive.");
        }
        this.signingKey = decoded;
        this.issuer = issuer;
        this.accessTokenTtlSeconds = accessTokenTtlSeconds;
        this.clock = clock;
    }

    public String generateAccessToken(AuthenticatedUser user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plusSeconds(accessTokenTtlSeconds);

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject(String.valueOf(user.getId()))
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(expiresAt))
                .claim("role", user.getRole().name())
                .claim("ver", user.getTokenVersion())
                .build();

        try {
            SignedJWT signedJwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            signedJwt.sign(new MACSigner(signingKey));
            return signedJwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to sign JWT access token.", ex);
        }
    }

    public Optional<VerifiedAccessToken> verifyAndParse(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            SignedJWT signedJwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(signedJwt.getHeader().getAlgorithm())) {
                return Optional.empty();
            }
            if (!signedJwt.verify(new MACVerifier(signingKey))) {
                return Optional.empty();
            }

            JWTClaimsSet claims = signedJwt.getJWTClaimsSet();
            if (!issuer.equals(claims.getIssuer())) {
                return Optional.empty();
            }

            Date exp = claims.getExpirationTime();
            Instant now = clock.instant();
            if (exp == null || !exp.toInstant().isAfter(now)) {
                return Optional.empty();
            }

            Long userId = Long.parseLong(claims.getSubject());
            Number ver = (Number) claims.getClaim("ver");
            String roleStr = claims.getStringClaim("role");
            String jti = claims.getJWTID();
            if (ver == null || roleStr == null || jti == null) {
                return Optional.empty();
            }
            RoleName role = RoleName.valueOf(roleStr);
            return Optional.of(new VerifiedAccessToken(userId, role, ver.intValue(), jti, exp.toInstant()));
        } catch (ParseException | JOSEException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    public long getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }

    public record VerifiedAccessToken(
            Long userId,
            RoleName role,
            int tokenVersion,
            String jwtId,
            Instant expiresAt
    ) {
    }
}
