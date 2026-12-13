package com.lending.bff.cache;

/** Every Redis key the BFF uses, in one place (documented in the README). */
public final class CacheKeys {

    /** All enabled routes + rules + services. */
    public static final String ROUTES = "bff:routes";

    private CacheKeys() {
    }

    /** Is this session still active (not logged out)? */
    public static String session(String sessionId) {
        return "bff:session:" + sessionId;
    }

    /** customerId + status of a user. */
    public static String customer(String userId) {
        return "bff:customer:" + userId;
    }

    /** Fixed-window counter. The key value is hashed, so no mobile number is stored in Redis. */
    public static String rateLimit(long routeId, String keySource, String hashedKey) {
        return "bff:rl:" + routeId + ":" + keySource + ":" + hashedKey;
    }
}
