package com.lending.common.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Keyed one-way hash (HMAC-SHA256). Used where we must find or compare a secret without
 * storing it: PAN uniqueness ("blind index"), OTP codes and refresh tokens.
 * Unlike a plain SHA-256, an attacker with only the database cannot brute-force a 6-digit
 * OTP or a PAN, because the key lives outside the database.
 */
public class HmacHasher {

    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;

    /** @param base64Key a Base64-encoded key of at least 32 bytes */
    public HmacHasher(String base64Key) {
        byte[] raw = Base64.getDecoder().decode(base64Key);
        if (raw.length < 32) {
            throw new IllegalArgumentException("HMAC key must be at least 32 bytes");
        }
        this.key = new SecretKeySpec(raw, ALGORITHM);
    }

    /** @return lowercase hex HMAC (64 chars) */
    public String hash(String value) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Hashing failed", e);
        }
    }

    /** Constant-time check of a candidate value against a stored hash. */
    public boolean matches(String candidate, String expectedHash) {
        if (candidate == null || expectedHash == null) {
            return false;
        }
        return java.security.MessageDigest.isEqual(
                hash(candidate).getBytes(StandardCharsets.US_ASCII),
                expectedHash.getBytes(StandardCharsets.US_ASCII));
    }
}
