package com.lending.kyc.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.lending.kyc.request.KycStatus;
import org.junit.jupiter.api.Test;

class KycDecisionTest {

    @Test
    void matchingNameAndDobIsVerified() {
        assertThat(KycDecision.decide(new MatchResult(0.97, true, 0.85)).status()).isEqualTo(KycStatus.VERIFIED);
    }

    @Test
    void scoreExactlyAtThresholdIsVerified() {
        assertThat(KycDecision.decide(new MatchResult(0.85, true, 0.85)).status()).isEqualTo(KycStatus.VERIFIED);
    }

    @Test
    void lowNameScoreIsRejectedAsNameMismatch() {
        KycDecision decision = KycDecision.decide(new MatchResult(0.62, true, 0.85));
        assertThat(decision.status()).isEqualTo(KycStatus.REJECTED);
        assertThat(decision.failureCode()).isEqualTo("NAME_MISMATCH");
    }

    @Test
    void dobMismatchIsRejectedEvenWithPerfectName() {
        KycDecision decision = KycDecision.decide(new MatchResult(1.0, false, 0.85));
        assertThat(decision.status()).isEqualTo(KycStatus.REJECTED);
        assertThat(decision.failureCode()).isEqualTo("DOB_MISMATCH");
    }

    @Test
    void notFoundIsRejected() {
        assertThat(KycDecision.notFound().status()).isEqualTo(KycStatus.REJECTED);
        assertThat(KycDecision.notFound().failureCode()).isEqualTo("CKYC_NOT_FOUND");
    }
}
