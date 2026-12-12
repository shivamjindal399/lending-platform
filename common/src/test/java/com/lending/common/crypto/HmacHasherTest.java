package com.lending.common.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class HmacHasherTest {

    private final HmacHasher hasher = new HmacHasher(Base64.getEncoder().encodeToString(new byte[32]));

    @Test
    void sameInputGivesSameHash() {
        assertThat(hasher.hash("ABCDE1234F")).isEqualTo(hasher.hash("ABCDE1234F")).hasSize(64);
    }

    @Test
    void differentKeyGivesDifferentHash() {
        byte[] otherKey = new byte[32];
        otherKey[0] = 1;
        HmacHasher other = new HmacHasher(Base64.getEncoder().encodeToString(otherKey));

        assertThat(other.hash("123456")).isNotEqualTo(hasher.hash("123456"));
    }

    @Test
    void matchesChecksCandidateAgainstStoredHash() {
        String stored = hasher.hash("123456");

        assertThat(hasher.matches("123456", stored)).isTrue();
        assertThat(hasher.matches("654321", stored)).isFalse();
        assertThat(hasher.matches(null, stored)).isFalse();
    }
}
