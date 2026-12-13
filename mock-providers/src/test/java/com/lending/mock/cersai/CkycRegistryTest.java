package com.lending.mock.cersai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CkycRegistryTest {

    private final CkycRegistry registry = new CkycRegistry(JsonMapper.builder().build());

    CkycRegistryTest() throws Exception {
    }

    @Test
    void loadsCannedRecordsByPan() {
        assertThat(registry.find("ABCDE1234F")).hasValueSatisfying(r -> {
            assertThat(r.behaviour()).isEqualTo("FOUND");
            assertThat(r.ckycNumber()).hasSize(14);
            assertThat(r.addresses()).isNotEmpty();
        });
        assertThat(registry.find("ZZZZZ0000Z")).isEmpty();
    }

    @Test
    void panOfTheSameFamilyBehavesLikeTheCannedOne() {
        assertThat(registry.find("ABCDE0042F")).hasValueSatisfying(
                r -> assertThat(r.fullName()).isEqualTo("RAHUL SHARMA"));
        assertThat(registry.find("ABCDE0042G")).isEmpty();
    }

    @Test
    void findsRecordByCkycNumber() {
        assertThat(registry.findByCkycNumber("30012345678901")).hasValueSatisfying(
                r -> assertThat(r.fullName()).isEqualTo("RAHUL SHARMA"));
    }

    @Test
    void flakyFailsTwiceThenSucceeds() {
        assertThat(registry.flakyShouldFail("k")).isTrue();
        assertThat(registry.flakyShouldFail("k")).isTrue();
        assertThat(registry.flakyShouldFail("k")).isFalse();
        assertThat(registry.flakyShouldFail("k")).isTrue();
    }
}
