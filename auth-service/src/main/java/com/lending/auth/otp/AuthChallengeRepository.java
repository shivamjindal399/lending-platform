package com.lending.auth.otp;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuthChallengeRepository extends JpaRepository<AuthChallenge, String> {

    /** Newest challenge of any status: used for the resend cooldown. */
    Optional<AuthChallenge> findFirstByAuthTypeAndIdentityTypeAndIdentityValueOrderByCreatedAtDesc(
            String authType, String identityType, String identityValue);

    /**
     * Newest PENDING challenge, locked with SELECT ... FOR UPDATE so two parallel verify calls
     * cannot both read attempt_count = 2 and get a 4th try.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AuthChallenge> findFirstByAuthTypeAndIdentityTypeAndIdentityValueAndStatusOrderByCreatedAtDesc(
            String authType, String identityType, String identityValue, ChallengeStatus status);

    /** A new OTP makes older pending ones unusable. */
    @Modifying
    @Query("""
            update AuthChallenge c set c.status = com.lending.auth.otp.ChallengeStatus.SUPERSEDED
            where c.authType = :authType and c.identityType = :identityType
              and c.identityValue = :identityValue and c.status = com.lending.auth.otp.ChallengeStatus.PENDING
            """)
    int supersedePending(@Param("authType") String authType,
                         @Param("identityType") String identityType,
                         @Param("identityValue") String identityValue);

    /** Used by the lockout policy: how many OTPs were locked recently for this identity. */
    long countByIdentityTypeAndIdentityValueAndStatusAndCreatedAtAfter(
            String identityType, String identityValue, ChallengeStatus status, Instant after);
}
