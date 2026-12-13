package com.lending.customer.customer;

import com.lending.common.error.ApiException;
import com.lending.customer.config.CustomerProperties;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import org.springframework.stereotype.Component;

/** Lending eligibility: age (in completed years, today) must be within [minAge, maxAge]. */
@Component
public class AgeEligibility {

    private final int minAge;
    private final int maxAge;
    private final Clock clock;

    public AgeEligibility(CustomerProperties properties, Clock clock) {
        this.minAge = properties.minAge();
        this.maxAge = properties.maxAge();
        this.clock = clock;
    }

    public void check(LocalDate dob) {
        int age = Period.between(dob, LocalDate.now(clock)).getYears();
        if (age < minAge || age > maxAge) {
            throw new ApiException(CustomerErrorCode.NOT_ELIGIBLE_AGE,
                    "Applicant must be between " + minAge + " and " + maxAge + " years old");
        }
    }
}
