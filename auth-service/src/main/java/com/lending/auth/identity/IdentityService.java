package com.lending.auth.identity;

import com.lending.auth.audit.AuditEventType;
import com.lending.auth.audit.AuditService;
import com.lending.auth.method.VerifiedIdentity;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Links a verified identity to a user, creating the user on first successful login. */
@Service
public class IdentityService {

    private final UserRepository userRepository;
    private final AuthIdentityRepository identityRepository;
    private final AuditService auditService;
    private final Clock clock;

    public IdentityService(UserRepository userRepository, AuthIdentityRepository identityRepository,
                           AuditService auditService, Clock clock) {
        this.userRepository = userRepository;
        this.identityRepository = identityRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    /**
     * Existing identity -> its user. New identity -> new user + identity.
     * The UNIQUE(identity_type, identity_value) constraint is the final guard against duplicates.
     */
    @Transactional
    public UserLink findOrCreateUser(VerifiedIdentity identity) {
        Optional<AuthIdentity> existing = identityRepository
                .findByIdentityTypeAndIdentityValue(identity.identityType(), identity.identityValue());
        if (existing.isPresent()) {
            return new UserLink(existing.get().getUserId(), false);
        }

        Instant now = clock.instant();
        User user = userRepository.save(new User(UUID.randomUUID().toString(), now));
        identityRepository.save(new AuthIdentity(UUID.randomUUID().toString(), user.getId(),
                identity.identityType(), identity.identityValue(), now));
        auditService.event(AuditEventType.USER_CREATED).userId(user.getId())
                .identity(identity.identityType(), identity.identityValue()).save();
        return new UserLink(user.getId(), true);
    }

    @Transactional(readOnly = true)
    public Optional<String> findIdentityValue(String userId, String identityType) {
        return identityRepository.findFirstByUserIdAndIdentityType(userId, identityType)
                .map(AuthIdentity::getIdentityValue);
    }
}
