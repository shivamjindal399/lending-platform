package com.lending.auth.lockout;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthLockoutRepository extends JpaRepository<AuthLockout, Long> {

    Optional<AuthLockout> findFirstByIdentityTypeAndIdentityValueAndLockedUntilAfterOrderByLockedUntilDesc(
            String identityType, String identityValue, Instant now);
}
