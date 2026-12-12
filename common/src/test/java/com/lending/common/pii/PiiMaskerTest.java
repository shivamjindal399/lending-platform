package com.lending.common.pii;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PiiMaskerTest {

    @Test
    void masksPanKeepingOnlyDigits() {
        assertThat(PiiMasker.maskPan("ABCDE1234F")).isEqualTo("XXXXX1234X");
    }

    @Test
    void masksMalformedPanCompletely() {
        assertThat(PiiMasker.maskPan("ABC")).isEqualTo("XXXXXXXXXX");
        assertThat(PiiMasker.maskPan(null)).isNull();
    }

    @Test
    void masksMobileKeepingLastFour() {
        assertThat(PiiMasker.maskMobile("9876543210")).isEqualTo("XXXXXX3210");
    }

    @Test
    void masksEmailLocalPart() {
        assertThat(PiiMasker.maskEmail("john.doe@mail.com")).isEqualTo("j*******@mail.com");
        assertThat(PiiMasker.maskEmail("a@mail.com")).isEqualTo("***@mail.com");
    }
}
