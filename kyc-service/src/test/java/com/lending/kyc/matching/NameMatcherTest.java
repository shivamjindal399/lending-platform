package com.lending.kyc.matching;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NameMatcherTest {

    private final NameMatcher matcher = new NameMatcher();

    @ParameterizedTest
    @CsvSource({
            "Rahul Sharma,        RAHUL SHARMA",
            "rahul  sharma,       RAHUL SHARMA",
            "Mr. Rahul Sharma,    RAHUL SHARMA",
            "Sharma Rahul,        RAHUL SHARMA",
            "Rahul Sharmaa,       RAHUL SHARMA",
            "Rahul K Sharma,      RAHUL KUMAR SHARMA"})
    void sameOrNearlySameNamesPassTheDefaultThreshold(String customer, String registry) {
        assertThat(matcher.score(customer, registry)).isGreaterThanOrEqualTo(0.85);
    }

    @ParameterizedTest
    @CsvSource({
            "Priya Verma,  ANITA DESAI",
            "Rahul Sharma, NEHA GUPTA"})
    void differentPeopleFail(String customer, String registry) {
        assertThat(matcher.score(customer, registry)).isLessThan(0.85);
    }

    @Test
    void identicalNamesScoreOne() {
        assertThat(matcher.score("Rahul Sharma", "RAHUL SHARMA")).isEqualTo(1.0);
    }

    @Test
    void emptyNameScoresZero() {
        assertThat(matcher.score("", "RAHUL SHARMA")).isZero();
        assertThat(matcher.score(null, "RAHUL SHARMA")).isZero();
    }

    @Test
    void normaliseDropsTitlesAccentsAndPunctuation() {
        assertThat(NameMatcher.normalise("Dr. José  O'Neil")).isEqualTo("JOSE O NEIL");
    }
}
