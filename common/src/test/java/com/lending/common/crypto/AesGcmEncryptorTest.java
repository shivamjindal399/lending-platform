package com.lending.common.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class AesGcmEncryptorTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[32]);
    private final AesGcmEncryptor encryptor = new AesGcmEncryptor(KEY);

    @Test
    void decryptReturnsOriginalValue() {
        String cipherText = encryptor.encrypt("ABCDE1234F");

        assertThat(cipherText).doesNotContain("ABCDE1234F");
        assertThat(encryptor.decrypt(cipherText)).isEqualTo("ABCDE1234F");
    }

    @Test
    void sameValueEncryptsDifferentlyEachTime() {
        assertThat(encryptor.encrypt("1990-01-15")).isNotEqualTo(encryptor.encrypt("1990-01-15"));
    }

    @Test
    void tamperedCipherTextIsRejected() {
        byte[] raw = Base64.getDecoder().decode(encryptor.encrypt("secret"));
        raw[raw.length - 1] ^= 1;

        assertThatThrownBy(() -> encryptor.decrypt(Base64.getEncoder().encodeToString(raw)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void nullStaysNull() {
        assertThat(encryptor.encrypt(null)).isNull();
        assertThat(encryptor.decrypt(null)).isNull();
    }

    @Test
    void rejectsWrongKeySize() {
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
        assertThatThrownBy(() -> new AesGcmEncryptor(shortKey)).isInstanceOf(IllegalArgumentException.class);
    }
}
