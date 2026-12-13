package com.lending.auth.method;

import com.lending.auth.api.dto.IntrospectResponse;
import com.lending.auth.api.dto.TokenResponse;
import com.lending.auth.identity.IdentityService;
import com.lending.auth.identity.UserLink;
import com.lending.auth.session.IssuedSession;
import com.lending.auth.session.SessionService;
import com.lending.auth.token.AccessClaims;
import com.lending.auth.token.AccessToken;
import com.lending.auth.token.AccessTokenService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * The core login flow, the same for every auth method:
 * verify (method-specific) -> find or create user -> create session -> issue tokens.
 * Adding a method never touches this class.
 */
@Service
public class AuthFlowService {

    private final AuthMethodRegistry methods;
    private final IdentityService identityService;
    private final SessionService sessionService;
    private final AccessTokenService accessTokenService;
    private final Clock clock;

    public AuthFlowService(AuthMethodRegistry methods, IdentityService identityService, SessionService sessionService,
                           AccessTokenService accessTokenService, Clock clock) {
        this.methods = methods;
        this.identityService = identityService;
        this.sessionService = sessionService;
        this.accessTokenService = accessTokenService;
        this.clock = clock;
    }

    public InitiateResult initiate(String authType, Map<String, String> params, ClientInfo client) {
        return methods.get(authType).initiate(new AuthRequest(params, client));
    }

    public TokenResponse verify(String authType, Map<String, String> params, ClientInfo client) {
        VerifiedIdentity identity = methods.get(authType).verify(new AuthRequest(params, client));
        UserLink user = identityService.findOrCreateUser(identity);
        IssuedSession session = sessionService.create(user.userId(), authType, client);
        return tokens(session, user.newUser());
    }

    public TokenResponse refresh(String refreshToken, ClientInfo client) {
        return tokens(sessionService.rotate(refreshToken, client), false);
    }

    public void logout(String sessionId, ClientInfo client) {
        sessionService.revoke(sessionId, "LOGOUT", client);
    }

    /** Token is valid only if the JWT checks out AND its session is still active in the database. */
    public IntrospectResponse introspect(String token) {
        Optional<AccessClaims> claims = accessTokenService.verify(token)
                .filter(c -> sessionService.findActive(c.sessionId()).isPresent());
        if (claims.isEmpty()) {
            return IntrospectResponse.inactive();
        }
        AccessClaims c = claims.get();
        String mobile = identityService.findIdentityValue(c.userId(), IdentityTypes.MOBILE).orElse(null);
        return IntrospectResponse.active(c.userId(), c.sessionId(), mobile, c.expiresAt());
    }

    private TokenResponse tokens(IssuedSession session, boolean newUser) {
        Instant now = clock.instant(); // read once, so expiresIn is exact
        AccessToken access = accessTokenService.issueAt(session.userId(), session.sessionId(), now);
        return new TokenResponse(
                session.userId(),
                session.sessionId(),
                newUser,
                "Bearer",
                access.value(),
                Duration.between(now, access.expiresAt()).toSeconds(),
                session.refreshToken(),
                Duration.between(now, session.refreshExpiresAt()).toSeconds());
    }
}
