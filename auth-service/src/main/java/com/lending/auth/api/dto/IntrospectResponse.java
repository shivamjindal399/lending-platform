package com.lending.auth.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/** Like RFC 7662: {"active": false} says nothing more, so an invalid token leaks no data. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record IntrospectResponse(boolean active, String userId, String sessionId, String mobile, Instant expiresAt) {

    public static IntrospectResponse inactive() {
        return new IntrospectResponse(false, null, null, null, null);
    }

    public static IntrospectResponse active(String userId, String sessionId, String mobile, Instant expiresAt) {
        return new IntrospectResponse(true, userId, sessionId, mobile, expiresAt);
    }
}
