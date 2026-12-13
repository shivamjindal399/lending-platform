package com.lending.auth.lockout;

import com.lending.auth.audit.AuditEventType;
import com.lending.auth.audit.AuditService;
import com.lending.auth.config.AuthProperties;
import com.lending.auth.method.AuthErrorCode;
import com.lending.auth.method.ClientInfo;
import com.lending.auth.otp.AuthChallengeRepository;
import com.lending.auth.otp.ChallengeStatus;
import com.lending.common.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;

/**
 * Identity-level lockout, on top of the per-OTP attempt limit:
 * if an identity locks N OTP challenges within the window, all logins for it are blocked
 * for the lockout duration. Works for any method, and before a user even exists.
 */
@Service
public class LockoutService {

    private final AuthLockoutRepository lockoutRepository;
    private final AuthChallengeRepository challengeRepository;
    private final AuditService auditService;
    private final AuthProperties.Lockout policy;
    private final Clock clock;

    public LockoutService(AuthLockoutRepository lockoutRepository, AuthChallengeRepository challengeRepository,
                          AuditService auditService, AuthProperties properties, Clock clock) {
        this.lockoutRepository = lockoutRepository;
        this.challengeRepository = challengeRepository;
        this.auditService = auditService;
        this.policy = properties.lockout();
        this.clock = clock;
    }

    /** Throws ACCOUNT_LOCKED if the identity is currently locked out. */
    public void ensureNotLocked(String authType, String identityType, String identityValue, ClientInfo client) {
        lockoutRepository
                .findFirstByIdentityTypeAndIdentityValueAndLockedUntilAfterOrderByLockedUntilDesc(
                        identityType, identityValue, clock.instant())
                .ifPresent(lockout -> {
                    auditService.event(AuditEventType.LOGIN_BLOCKED).authType(authType)
                            .identity(identityType, identityValue).reason("ACCOUNT_LOCKED").client(client).save();
                    throw new ApiException(AuthErrorCode.ACCOUNT_LOCKED,
                            "Too many failed attempts, try again after " + lockout.getLockedUntil());
                });
    }

    /** Called after a challenge gets LOCKED; creates a lockout once the threshold is reached. */
    public void onChallengeLocked(String authType, String identityType, String identityValue, ClientInfo client) {
        Instant now = clock.instant();
        long lockedRecently = challengeRepository.countByIdentityTypeAndIdentityValueAndStatusAndCreatedAtAfter(
                identityType, identityValue, ChallengeStatus.LOCKED, now.minus(policy.window()));
        if (lockedRecently >= policy.lockedChallengesThreshold()) {
            lockoutRepository.save(new AuthLockout(identityType, identityValue, "REPEATED_OTP_FAILURES",
                    now, now.plus(policy.duration())));
            auditService.event(AuditEventType.ACCOUNT_LOCKED).authType(authType)
                    .identity(identityType, identityValue).reason("REPEATED_OTP_FAILURES").client(client).save();
        }
    }
}
