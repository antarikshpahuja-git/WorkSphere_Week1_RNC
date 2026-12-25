package com.worksphere.service;

import com.worksphere.repository.RefreshTokenRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RefreshTokenCleanupServiceTest {

    @Test
    void purgeUsesCurrentTimeAndConfiguredRetentionWindow() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        Instant now = Instant.parse("2026-12-25T12:00:00Z");
        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);

        RefreshTokenCleanupService service = new RefreshTokenCleanupService(
                repository,
                86400L,
                5L,
                fixedClock
        );

        when(repository.deleteExpiredAndLongRevoked(now, now.minusSeconds(86400L))).thenReturn(4);

        int deleted = service.purgeExpiredAndLongRevokedTokens();
        assertThat(deleted).isEqualTo(4);
        verify(repository).deleteExpiredAndLongRevoked(now, now.minusSeconds(86400L));
    }

    @Test
    void retentionWindowNeverDropsBelowReuseGraceWindow() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        Instant now = Instant.parse("2026-12-25T12:00:00Z");
        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);

        RefreshTokenCleanupService service = new RefreshTokenCleanupService(
                repository,
                1L,
                15L,
                fixedClock
        );

        assertThat(service.getEffectiveRevokedRetentionSeconds()).isEqualTo(15L);

        service.purgeExpiredAndLongRevokedTokens();
        verify(repository).deleteExpiredAndLongRevoked(now, now.minusSeconds(15L));
    }

    @Test
    void rejectsNegativeRetentionOrGraceWindow() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC);

        assertThatThrownBy(() -> new RefreshTokenCleanupService(repository, -1L, 5L, fixedClock))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RefreshTokenCleanupService(repository, 60L, -1L, fixedClock))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
