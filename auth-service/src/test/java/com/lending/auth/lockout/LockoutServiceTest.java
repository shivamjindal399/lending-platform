package com.lending.auth.lockout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lending.auth.TestFixtures;
import com.lending.auth.audit.AuditService;
import com.lending.auth.method.AuthErrorCode;
import com.lending.auth.otp.AuthChallengeRepository;
import com.lending.auth.otp.ChallengeStatus;
import com.lending.common.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class LockoutServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
    private static final String MOBILE = "9876543210";

    private final AuthLockoutRepository lockoutRepository = mock(AuthLockoutRepository.class);
    private final AuthChallengeRepository challengeRepository = mock(AuthChallengeRepository.class);
    private final AuditService auditService = mock(AuditService.class);
    private LockoutService lockoutService;

    @BeforeEach
    void setUp() {
        when(auditService.event(any())).thenReturn(mock(AuditService.Entry.class, RETURNS_SELF));
        lockoutService = new LockoutService(lockoutRepository, challengeRepository, auditService,
                TestFixtures.properties(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void thirdLockedOtpWithinAnHourLocksTheMobileFor30Minutes() {
        when(challengeRepository.countByIdentityTypeAndIdentityValueAndStatusAndCreatedAtAfter(
                "MOBILE", MOBILE, ChallengeStatus.LOCKED, NOW.minusSeconds(3600))).thenReturn(3L);

        lockoutService.onChallengeLocked("MOBILE_OTP", "MOBILE", MOBILE, null);

        ArgumentCaptor<AuthLockout> saved = ArgumentCaptor.forClass(AuthLockout.class);
        verify(lockoutRepository).save(saved.capture());
        assertThat(saved.getValue().getLockedUntil()).isEqualTo(NOW.plusSeconds(1800));
    }

    @Test
    void belowThresholdNoLockout() {
        when(challengeRepository.countByIdentityTypeAndIdentityValueAndStatusAndCreatedAtAfter(
                eq("MOBILE"), eq(MOBILE), eq(ChallengeStatus.LOCKED), any())).thenReturn(2L);

        lockoutService.onChallengeLocked("MOBILE_OTP", "MOBILE", MOBILE, null);

        verify(lockoutRepository, never()).save(any());
    }

    @Test
    void activeLockoutBlocksLogin() {
        when(lockoutRepository.findFirstByIdentityTypeAndIdentityValueAndLockedUntilAfterOrderByLockedUntilDesc(
                "MOBILE", MOBILE, NOW))
                .thenReturn(Optional.of(new AuthLockout("MOBILE", MOBILE, "TEST", NOW, NOW.plusSeconds(600))));

        assertThatThrownBy(() -> lockoutService.ensureNotLocked("MOBILE_OTP", "MOBILE", MOBILE, null))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(AuthErrorCode.ACCOUNT_LOCKED));
    }
}
