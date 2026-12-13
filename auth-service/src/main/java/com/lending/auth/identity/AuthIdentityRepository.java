package com.lending.auth.identity;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthIdentityRepository extends JpaRepository<AuthIdentity, String> {

    Optional<AuthIdentity> findByIdentityTypeAndIdentityValue(String identityType, String identityValue);

    Optional<AuthIdentity> findFirstByUserIdAndIdentityType(String userId, String identityType);
}
