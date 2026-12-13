package com.lending.auth.otp;

import com.lending.auth.audit.AuditEventType;
import com.lending.auth.audit.AuditService;
import com.lending.auth.config.AuthProperties;
import com.lending.auth.lockout.LockoutService;
import com.lending.auth.method.AuthErrorCode;
import com.lending.auth.method.ClientInfo;
import com.lending.common.crypto.HmacHasher;
import com.lending.common.error.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * OTP challenge rules, independent of the channel. Mobile OTP uses it today;
 * email OTP would reuse it as-is with identity type EMAIL and an email sender.
 */
@Service
public class OtpService {

    private final AuthChallengeRepository challengeRepository;
    private final OtpGenerator otpGenerator;
    private final HmacHasher hasher;
    private final LockoutService lockoutService;
    private final AuditService auditService;
    private final AuthProperties.Otp rules;
    private final Clock clock;

    public OtpService(AuthChallengeRepository challengeRepository, OtpGenerator otpGenerator, HmacHasher hasher,
                      LockoutService lockoutService, AuditService auditService, AuthProperties properties, Clock clock) {
        this.challengeRepository = challengeRepository;
        this.otpGenerator = otpGenerator;
        this.hasher = hasher;
        this.lockoutService = lockoutService;
        this.auditService = auditService;
        this.rules = properties.otp();
        this.clock = clock;
    }

    /** Creates a new challenge after checking the resend cooldown. Older pending OTPs stop working. */
    @Transactional
    public IssuedOtp issue(String authType, String identityType, String identityValue, ClientInfo client) {
        Instant now = clock.instant();
        challengeRepository
                .findFirstByAuthTypeAndIdentityTypeAndIdentityValueOrderByCreatedAtDesc(authType, identityType, identityValue)
                .filter(latest -> latest.getCreatedAt().plus(rules.resendCooldown()).isAfter(now))
                .ifPresent(latest -> {
                    long waitSeconds = Duration.between(now, latest.getCreatedAt().plus(rules.resendCooldown()))
                            .toSeconds() + 1;
                    throw new ApiException(AuthErrorCode.OTP_RESEND_COOLDOWN,
                            "Please wait " + waitSeconds + " seconds before requesting another OTP");
                });

        challengeRepository.supersedePending(authType, identityType, identityValue);

        String challengeId = UUID.randomUUID().toString();
        String otp = otpGenerator.generate(rules.length());
        AuthChallenge challenge = new AuthChallenge(challengeId, authType, identityType, identityValue,
                hashOf(challengeId, otp), rules.maxAttempts(), now, now.plus(rules.ttl()));
        challengeRepository.save(challenge);

        auditService.event(AuditEventType.OTP_ISSUED).authType(authType).identity(identityType, identityValue)
                .challengeId(challengeId).client(client).save();
        return new IssuedOtp(challengeId, otp, challenge.getExpiresAt());
    }

    /** The SMS never went out, so the challenge must not count as a usable OTP. */
    @Transactional
    public void markSendFailed(String challengeId, String authType, String identityType, String identityValue) {
        challengeRepository.findById(challengeId).ifPresent(AuthChallenge::markSendFailed);
        auditService.event(AuditEventType.OTP_SEND_FAILED).authType(authType).identity(identityType, identityValue)
                .challengeId(challengeId).save();
    }

    /** No OTP waiting: say "locked" if the last one was locked (clearer for the user), else "not found". */
    private ApiException noActiveChallenge(String authType, String identityType, String identityValue,
                                           ClientInfo client) {
        boolean lastWasLocked = challengeRepository
                .findFirstByAuthTypeAndIdentityTypeAndIdentityValueOrderByCreatedAtDesc(authType, identityType,
                        identityValue)
                .map(c -> c.getStatus() == ChallengeStatus.LOCKED)
                .orElse(false);
        audit(AuditEventType.VERIFY_FAILED, authType, identityType, identityValue, null,
                lastWasLocked ? "OTP_LOCKED" : "NO_ACTIVE_OTP", client);
        return new ApiException(lastWasLocked ? AuthErrorCode.OTP_LOCKED : AuthErrorCode.OTP_NOT_FOUND);
    }

    /**
     * Checks the OTP against the newest pending challenge. Throws on any failure.
     *
     * noRollbackFor: a wrong OTP must still save the attempt count, the LOCKED status and the
     * audit rows, even though the request ends with an error.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public void verify(String authType, String identityType, String identityValue, String otp, ClientInfo client) {
        AuthChallenge challenge = challengeRepository
                .findFirstByAuthTypeAndIdentityTypeAndIdentityValueAndStatusOrderByCreatedAtDesc(
                        authType, identityType, identityValue, ChallengeStatus.PENDING)
                .orElseThrow(() -> noActiveChallenge(authType, identityType, identityValue, client));
        Instant now = clock.instant();

        if (challenge.isExpired(now)) {
            challenge.markExpired();
            audit(AuditEventType.VERIFY_FAILED, authType, identityType, identityValue, challenge.getId(), "EXPIRED", client);
            throw new ApiException(AuthErrorCode.OTP_EXPIRED);
        }

        if (hasher.matches(challenge.getId() + ":" + otp, challenge.getSecretHash())) {
            challenge.markVerified(now);
            audit(AuditEventType.VERIFY_SUCCEEDED, authType, identityType, identityValue, challenge.getId(), null, client);
            return;
        }

        boolean nowLocked = challenge.registerFailedAttempt();
        audit(AuditEventType.VERIFY_FAILED, authType, identityType, identityValue, challenge.getId(), "WRONG_OTP", client);
        if (nowLocked) {
            audit(AuditEventType.OTP_LOCKED, authType, identityType, identityValue, challenge.getId(), "MAX_ATTEMPTS", client);
            lockoutService.onChallengeLocked(authType, identityType, identityValue, client);
            throw new ApiException(AuthErrorCode.OTP_LOCKED);
        }
        throw new ApiException(AuthErrorCode.OTP_INVALID,
                "Incorrect OTP, " + challenge.remainingAttempts() + " attempt(s) left");
    }

    /** The hash is bound to the challenge id, so the same OTP digits hash differently per challenge. */
    private String hashOf(String challengeId, String otp) {
        return hasher.hash(challengeId + ":" + otp);
    }

    private void audit(AuditEventType type, String authType, String identityType, String identityValue,
                       String challengeId, String reason, ClientInfo client) {
        auditService.event(type).authType(authType).identity(identityType, identityValue)
                .challengeId(challengeId).reason(reason).client(client).save();
    }
}
