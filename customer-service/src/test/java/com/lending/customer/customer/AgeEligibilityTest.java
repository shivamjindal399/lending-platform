package com.lending.customer.customer;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lending.common.error.ApiException;
import com.lending.customer.config.CustomerProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class AgeEligibilityTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 13);

    private final AgeEligibility eligibility = new AgeEligibility(
            new CustomerProperties("k", "k", 18, 65),
            Clock.fixed(Instant.parse("2026-12-13T10:00:00Z"), ZoneOffset.UTC));

    @Test
    void eighteenthBirthdayTodayIsEligible() {
        assertThatCode(() -> eligibility.check(TODAY.minusYears(18))).doesNotThrowAnyException();
    }

    @Test
    void oneDayBeforeEighteenIsNotEligible() {
        assertThatThrownBy(() -> eligibility.check(TODAY.minusYears(18).plusDays(1)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void sixtyFiveIsEligibleUntilTheSixtySixthBirthday() {
        assertThatCode(() -> eligibility.check(TODAY.minusYears(66).plusDays(1))).doesNotThrowAnyException();
        assertThatThrownBy(() -> eligibility.check(TODAY.minusYears(66))).isInstanceOf(ApiException.class);
    }
}
