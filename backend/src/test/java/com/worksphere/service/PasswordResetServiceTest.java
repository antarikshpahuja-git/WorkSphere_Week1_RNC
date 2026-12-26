package com.worksphere.service;

import com.worksphere.entity.PasswordResetTokenEntity;
import com.worksphere.entity.RoleEntity;
import com.worksphere.entity.RoleName;
import com.worksphere.entity.UserEntity;
import com.worksphere.exception.BadRequestException;
import com.worksphere.repository.PasswordResetTokenRepository;
import com.worksphere.repository.RefreshTokenRepository;
import com.worksphere.repository.UserRepository;
import com.worksphere.security.TokenHashUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PasswordResetServiceTest {

    private static final long TTL_SECONDS = 900L; // 15 minutes
    private static final String OLD_PASSWORD = "OldStrongPassword!123";
    private static final String NEW_PASSWORD = "NewStrongPassword!456";

    private MutableClock clock;
    private UserRepository userRepository;
    private PasswordResetTokenRepository tokenRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private PasswordEncoder passwordEncoder;
    private PasswordResetEmailService emailService;
    private PasswordResetService service;

    private UserEntity activeUser;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-25T10:00:00Z"));
        userRepository = mock(UserRepository.class);
        tokenRepository = mock(PasswordResetTokenRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        passwordEncoder = new BCryptPasswordEncoder(4); // fast cost for unit tests only
        emailService = mock(PasswordResetEmailService.class);

        service = new PasswordResetService(
                userRepository,
                tokenRepository,
                refreshTokenRepository,
                passwordEncoder,
                emailService,
                TransactionOperations.withoutTransaction(),
                TTL_SECONDS,
                clock
        );

        activeUser = new UserEntity();
        ReflectionTestUtils.setField(activeUser, "id", 42L);
        activeUser.setFullName("Jane Employee");
        activeUser.setEmail("jane@worksphere.local");
        activeUser.setPasswordHash(passwordEncoder.encode(OLD_PASSWORD));
        activeUser.setRole(new RoleEntity(RoleName.EMPLOYEE, "Employee"));
        activeUser.setActive(true);
        activeUser.setTokenVersion(3);
    }

    @Test
    void forgotPasswordStoresOnlyHashInvalidatesOldTokensAndSendsEmail() {
        when(userRepository.findByEmailIgnoreCase("jane@worksphere.local"))
                .thenReturn(Optional.of(activeUser));

        String response = service.requestPasswordReset("  JANE@WorkSphere.local ");
        assertThat(response).isEqualTo(PasswordResetService.GENERIC_FORGOT_MESSAGE);

        verify(tokenRepository).invalidateAllUnusedForUser(eq(42L), eq(clock.instant()));

        ArgumentCaptor<PasswordResetTokenEntity> entityCaptor = ArgumentCaptor.forClass(PasswordResetTokenEntity.class);
        verify(tokenRepository).save(entityCaptor.capture());

        ArgumentCaptor<String> rawTokenCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetEmail(
                eq("jane@worksphere.local"),
                eq("Jane Employee"),
                rawTokenCaptor.capture(),
                eq(15L)
        );

        String rawToken = rawTokenCaptor.getValue();
        PasswordResetTokenEntity saved = entityCaptor.getValue();
        assertThat(rawToken).isNotBlank();
        assertThat(saved.getTokenHash()).isEqualTo(TokenHashUtil.sha256Hex(rawToken));
        assertThat(saved.getTokenHash()).isNotEqualTo(rawToken);
        assertThat(saved.getExpiresAt()).isEqualTo(clock.instant().plusSeconds(TTL_SECONDS));
        assertThat(saved.getUsedAt()).isNull();
    }

    @Test
    void forgotPasswordForUnknownEmailReturnsSameGenericMessageWithoutSendingEmail() {
        when(userRepository.findByEmailIgnoreCase("nobody@worksphere.local"))
                .thenReturn(Optional.empty());

        String response = service.requestPasswordReset("nobody@worksphere.local");
        assertThat(response).isEqualTo(PasswordResetService.GENERIC_FORGOT_MESSAGE);

        verify(tokenRepository, never()).invalidateAllUnusedForUser(anyLong(), any());
        verify(tokenRepository, never()).save(any());
        verify(emailService, never()).sendPasswordResetEmail(anyString(), anyString(), anyString(), anyLong());
    }

    @Test
    void forgotPasswordForInactiveUserReturnsGenericMessageWithoutSendingEmail() {
        activeUser.setActive(false);
        when(userRepository.findByEmailIgnoreCase("jane@worksphere.local"))
                .thenReturn(Optional.of(activeUser));

        String response = service.requestPasswordReset("jane@worksphere.local");
        assertThat(response).isEqualTo(PasswordResetService.GENERIC_FORGOT_MESSAGE);

        verify(tokenRepository, never()).save(any());
        verify(emailService, never()).sendPasswordResetEmail(anyString(), anyString(), anyString(), anyLong());
    }

    @Test
    void resetPasswordWithValidTokenUpdatesHashIncrementsVersionAndRevokesSessions() {
        String rawToken = TokenHashUtil.generateOpaqueToken();
        PasswordResetTokenEntity tokenEntity = new PasswordResetTokenEntity();
        tokenEntity.setUser(activeUser);
        tokenEntity.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        tokenEntity.setExpiresAt(clock.instant().plusSeconds(300));

        when(tokenRepository.findByTokenHashForUpdate(TokenHashUtil.sha256Hex(rawToken)))
                .thenReturn(Optional.of(tokenEntity));
        when(refreshTokenRepository.revokeAllForUser(eq(42L), any())).thenReturn(2);

        service.resetPassword(rawToken, NEW_PASSWORD);

        assertThat(passwordEncoder.matches(OLD_PASSWORD, activeUser.getPasswordHash())).isFalse();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, activeUser.getPasswordHash())).isTrue();
        assertThat(activeUser.getTokenVersion()).isEqualTo(4);
        assertThat(tokenEntity.getUsedAt()).isEqualTo(clock.instant());

        verify(userRepository).save(activeUser);
        verify(tokenRepository).save(tokenEntity);
        verify(tokenRepository).invalidateAllUnusedForUser(eq(42L), eq(clock.instant()));
        verify(refreshTokenRepository).revokeAllForUser(eq(42L), eq(clock.instant()));
    }

    @Test
    void resetPasswordRejectsInvalidToken() {
        when(tokenRepository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resetPassword("nonexistent-token", NEW_PASSWORD))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("invalid");

        verify(userRepository, never()).save(any());
        verify(refreshTokenRepository, never()).revokeAllForUser(anyLong(), any());
    }

    @Test
    void resetPasswordRejectsExpiredToken() {
        String rawToken = TokenHashUtil.generateOpaqueToken();
        PasswordResetTokenEntity expired = new PasswordResetTokenEntity();
        expired.setUser(activeUser);
        expired.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        expired.setExpiresAt(clock.instant().minusSeconds(1));

        when(tokenRepository.findByTokenHashForUpdate(TokenHashUtil.sha256Hex(rawToken)))
                .thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.resetPassword(rawToken, NEW_PASSWORD))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("expired");

        assertThat(passwordEncoder.matches(OLD_PASSWORD, activeUser.getPasswordHash())).isTrue();
        assertThat(expired.getUsedAt()).isEqualTo(clock.instant());
        verify(tokenRepository).save(expired);
        verify(userRepository, never()).save(any());
        verify(refreshTokenRepository, never()).revokeAllForUser(anyLong(), any());
    }

    @Test
    void resetPasswordRejectsAlreadyUsedToken() {
        String rawToken = TokenHashUtil.generateOpaqueToken();
        PasswordResetTokenEntity used = new PasswordResetTokenEntity();
        used.setUser(activeUser);
        used.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        used.setExpiresAt(clock.instant().plusSeconds(600));
        used.markUsed(clock.instant().minusSeconds(30));

        when(tokenRepository.findByTokenHashForUpdate(TokenHashUtil.sha256Hex(rawToken)))
                .thenReturn(Optional.of(used));

        assertThatThrownBy(() -> service.resetPassword(rawToken, NEW_PASSWORD))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("already been used");

        assertThat(passwordEncoder.matches(OLD_PASSWORD, activeUser.getPasswordHash())).isTrue();
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetPasswordRejectsInactiveUserToken() {
        activeUser.setActive(false);
        String rawToken = TokenHashUtil.generateOpaqueToken();
        PasswordResetTokenEntity entity = new PasswordResetTokenEntity();
        entity.setUser(activeUser);
        entity.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        entity.setExpiresAt(clock.instant().plusSeconds(600));

        when(tokenRepository.findByTokenHashForUpdate(TokenHashUtil.sha256Hex(rawToken)))
                .thenReturn(Optional.of(entity));

        assertThatThrownBy(() -> service.resetPassword(rawToken, NEW_PASSWORD))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("invalid");

        assertThat(entity.getUsedAt()).isEqualTo(clock.instant());
        verify(tokenRepository).save(entity);
        verify(userRepository, never()).save(any());
        verify(refreshTokenRepository, never()).revokeAllForUser(anyLong(), any());
    }

    @Test
    void validateResetTokenIsReadOnlyAndAcceptsValidToken() {
        String rawToken = TokenHashUtil.generateOpaqueToken();
        PasswordResetTokenEntity tokenEntity = new PasswordResetTokenEntity();
        tokenEntity.setUser(activeUser);
        tokenEntity.setTokenHash(TokenHashUtil.sha256Hex(rawToken));
        tokenEntity.setExpiresAt(clock.instant().plusSeconds(300));

        when(tokenRepository.findByTokenHashWithUser(TokenHashUtil.sha256Hex(rawToken)))
                .thenReturn(Optional.of(tokenEntity));

        service.validateResetToken(rawToken);

        assertThat(tokenEntity.getUsedAt()).isNull();
        verify(tokenRepository, never()).save(any());
        verify(userRepository, never()).save(any());
        verify(refreshTokenRepository, never()).revokeAllForUser(anyLong(), any());
    }

    @Test
    void validateResetTokenRejectsInvalidUsedExpiredAndInactiveWithoutModifyingToken() {
        when(tokenRepository.findByTokenHashWithUser(anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.validateResetToken("missing-token"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("invalid");

        String usedRaw = TokenHashUtil.generateOpaqueToken();
        PasswordResetTokenEntity used = new PasswordResetTokenEntity();
        used.setUser(activeUser);
        used.setTokenHash(TokenHashUtil.sha256Hex(usedRaw));
        used.setExpiresAt(clock.instant().plusSeconds(300));
        used.markUsed(clock.instant().minusSeconds(10));
        when(tokenRepository.findByTokenHashWithUser(TokenHashUtil.sha256Hex(usedRaw)))
                .thenReturn(Optional.of(used));
        assertThatThrownBy(() -> service.validateResetToken(usedRaw))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("already been used");

        String expiredRaw = TokenHashUtil.generateOpaqueToken();
        PasswordResetTokenEntity expired = new PasswordResetTokenEntity();
        expired.setUser(activeUser);
        expired.setTokenHash(TokenHashUtil.sha256Hex(expiredRaw));
        expired.setExpiresAt(clock.instant().minusSeconds(1));
        when(tokenRepository.findByTokenHashWithUser(TokenHashUtil.sha256Hex(expiredRaw)))
                .thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> service.validateResetToken(expiredRaw))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("expired");
        assertThat(expired.getUsedAt()).isNull();

        activeUser.setActive(false);
        String inactiveRaw = TokenHashUtil.generateOpaqueToken();
        PasswordResetTokenEntity inactive = new PasswordResetTokenEntity();
        inactive.setUser(activeUser);
        inactive.setTokenHash(TokenHashUtil.sha256Hex(inactiveRaw));
        inactive.setExpiresAt(clock.instant().plusSeconds(300));
        when(tokenRepository.findByTokenHashWithUser(TokenHashUtil.sha256Hex(inactiveRaw)))
                .thenReturn(Optional.of(inactive));
        assertThatThrownBy(() -> service.validateResetToken(inactiveRaw))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("invalid");
        assertThat(inactive.getUsedAt()).isNull();

        verify(tokenRepository, never()).save(any());
        verify(userRepository, never()).save(any());
    }

    private static final class MutableClock extends Clock {
        private final Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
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
            return instant;
        }
    }
}
