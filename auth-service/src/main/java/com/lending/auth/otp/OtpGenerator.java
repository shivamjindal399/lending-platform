package com.lending.auth.otp;

import java.security.SecureRandom;
import org.springframework.stereotype.Component;

/** Cryptographically random numeric OTP (SecureRandom, never Math.random). */
@Component
public class OtpGenerator {

    private final SecureRandom random;

    public OtpGenerator(SecureRandom random) {
        this.random = random;
    }

    public String generate(int length) {
        StringBuilder otp = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            otp.append(random.nextInt(10));
        }
        return otp.toString();
    }
}
