package com.lending.kyc;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;

final class TestKeys {

    static final String AES_KEY = Base64.getEncoder().encodeToString(new byte[32]);

    private TestKeys() {
    }

    /** @return [base64 PKCS#8 private key, base64 X.509 public key] */
    static String[] ecKeyPair() {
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
