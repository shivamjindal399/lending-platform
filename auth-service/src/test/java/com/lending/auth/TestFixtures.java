package com.lending.auth;

import com.lending.auth.config.AuthProperties;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.util.Base64;

/** Shared test data: the same rules as application.yml, with throwaway keys. */
public final class TestFixtures {

    public static final String HMAC_KEY = Base64.getEncoder().encodeToString(new byte[32]);

    private TestFixtures() {
    }

    public static AuthProperties properties() {
        String[] keys = ecKeyPair();
        return new AuthProperties(
                new AuthProperties.Otp(6, Duration.ofMinutes(5), 3, Duration.ofSeconds(30)),
                new AuthProperties.Lockout(3, Duration.ofHours(1), Duration.ofMinutes(30)),
                new AuthProperties.Tokens("auth-service", "lending-app", Duration.ofMinutes(15), Duration.ofDays(30),
                        "test-key", keys[0], keys[1]),
                new AuthProperties.Sms("http://localhost", Duration.ofSeconds(1), Duration.ofSeconds(1)),
                HMAC_KEY,
                false);
    }

    /** @return [base64 PKCS#8 private key, base64 X.509 public key] */
    public static String[] ecKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            KeyPair pair = generator.generateKeyPair();
            return new String[] {
                    Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()),
                    Base64.getEncoder().encodeToString(pair.getPublic().getEncoded())};
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
