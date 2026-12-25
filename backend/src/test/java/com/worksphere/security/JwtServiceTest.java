package com.worksphere.security;

import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET = Base64.getEncoder()
            .encodeToString("unit-test-only-hs256-secret-32b!".getBytes());

    private static AuthenticatedUser sampleUser(RoleName role, int tokenVersion) {
        UserEntity entity = new UserEntity();
        ReflectionTestUtils.setField(entity, "id", 42L);
        entity.setFullName("Test User");
        entity.setEmail("user@worksphere.local");
        entity.setPasswordHash("$2a$12$dummyhash");
        entity.setRole(new RoleEntity(role, "role"));
        entity.setActive(true);
        entity.setTokenVersion(tokenVersion);
        return new AuthenticatedUser(entity);
    }

    @Test
    void generatesAndVerifiesValidAccessToken() {
        Instant fixedNow = Instant.parse("2026-12-24T10:00:00Z");
        JwtService jwtService = new JwtService(TEST_SECRET, "worksphere-api", 900, Clock.fixed(fixedNow, ZoneOffset.UTC));

        String token = jwtService.generateAccessToken(sampleUser(RoleName.MANAGER, 3));
        var parsed = jwtService.verifyAndParse(token);

        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(42L);
        assertThat(parsed.get().role()).isEqualTo(RoleName.MANAGER);
        assertThat(parsed.get().tokenVersion()).isEqualTo(3);
        assertThat(parsed.get().expiresAt()).isEqualTo(fixedNow.plusSeconds(900));
    }

    @Test
    void rejectsExpiredAccessToken() {
        Instant issuedAt = Instant.parse("2026-12-24T10:00:00Z");
        JwtService issuer = new JwtService(TEST_SECRET, "worksphere-api", 900, Clock.fixed(issuedAt, ZoneOffset.UTC));
        String token = issuer.generateAccessToken(sampleUser(RoleName.EMPLOYEE, 0));

        // 15 minutes + 1 second later
        JwtService verifier = new JwtService(
                TEST_SECRET,
                "worksphere-api",
                900,
                Clock.fixed(issuedAt.plusSeconds(901), ZoneOffset.UTC)
        );
        assertThat(verifier.verifyAndParse(token)).isEmpty();
    }

    @Test
    void rejectsTamperedSignature() {
        Instant now = Instant.parse("2026-12-24T10:00:00Z");
        JwtService jwtService = new JwtService(TEST_SECRET, "worksphere-api", 900, Clock.fixed(now, ZoneOffset.UTC));
        String token = jwtService.generateAccessToken(sampleUser(RoleName.EMPLOYEE, 0));

        String[] parts = token.split("\\.");
        byte[] sigBytes = Base64.getUrlDecoder().decode(parts[2]);
        sigBytes[0] ^= 0x01; // Flip a bit inside the actual 32-byte signature (avoids unused Base64URL trailing bits)
        parts[2] = Base64.getUrlEncoder().withoutPadding().encodeToString(sigBytes);
        String tampered = String.join(".", parts);

        assertThat(tampered).isNotEqualTo(token);
        assertThat(jwtService.verifyAndParse(tampered)).isEmpty();
    }

    @Test
    void rejectsShortOrInvalidSecret() {
        String shortSecret = Base64.getEncoder().encodeToString("too-short".getBytes());
        assertThatThrownBy(() -> new JwtService(shortSecret, "worksphere-api", 900))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
        assertThatThrownBy(() -> new JwtService("", "worksphere-api", 900))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void opaqueTokenHashIsDeterministicSha256Hex() {
        String raw = TokenHashUtil.generateOpaqueToken();
        String hash1 = TokenHashUtil.sha256Hex(raw);
        String hash2 = TokenHashUtil.sha256Hex(raw);

        assertThat(hash1).hasSize(64).isEqualTo(hash2).isNotEqualTo(raw);
    }
}
