package com.lending.bff.rules;

import com.lending.bff.gateway.BffErrorCode;
import com.lending.bff.gateway.GatewayContext;
import com.lending.bff.session.AccessClaims;
import com.lending.bff.session.AccessTokenVerifier;
import com.lending.bff.session.SessionService;
import com.lending.bff.session.SessionState;
import com.lending.common.error.ApiException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * AUTH_REQUIRED {} or {"endsSession": true} (logout)
 * 1. JWT checked locally (signature, expiry...)   -> 401 TOKEN_INVALID / TOKEN_EXPIRED
 * 2. Session still active (cache, else Auth)      -> 401 SESSION_REVOKED
 * Then the trusted user id / session id / mobile are put on the context for downstream headers.
 */
@Component
public class AuthRequiredRule implements GatewayRule {

    private final AccessTokenVerifier tokenVerifier;
    private final SessionService sessionService;

    public AuthRequiredRule(AccessTokenVerifier tokenVerifier, SessionService sessionService) {
        this.tokenVerifier = tokenVerifier;
        this.sessionService = sessionService;
    }

    @Override
    public String type() {
        return "AUTH_REQUIRED";
    }

    @Override
    public void before(GatewayContext ctx, JsonNode params) {
        if (ctx.accessToken() == null) {
            throw new ApiException(BffErrorCode.TOKEN_MISSING);
        }
        AccessClaims claims = tokenVerifier.verify(ctx.accessToken());
        SessionState session = sessionService.state(claims.sessionId(), ctx.accessToken());
        if (!session.active() || !claims.userId().equals(session.userId())) {
            throw new ApiException(BffErrorCode.SESSION_REVOKED);
        }
        ctx.authenticated(claims.userId(), claims.sessionId(), session.mobile());
    }

    @Override
    public void after(GatewayContext ctx, JsonNode params, int downstreamStatus) {
        if (params.path("endsSession").asBoolean(false) && downstreamStatus < 300) {
            sessionService.forget(ctx.sessionId()); // logout takes effect immediately
        }
    }
}
