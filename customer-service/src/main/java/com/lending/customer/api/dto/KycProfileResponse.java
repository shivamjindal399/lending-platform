package com.lending.customer.api.dto;

import com.lending.customer.customer.Customer;
import java.time.LocalDate;

/**
 * Unmasked data the KYC Service needs to query the registry and match the result.
 * Served only on /internal/customers/{id}/kyc-profile, which only kyc-service may call.
 */
public record KycProfileResponse(String customerId, String fullName, LocalDate dob, String gender, String pan,
                                 String status) {

    public static KycProfileResponse from(Customer c) {
        return new KycProfileResponse(c.getId(), c.getFullName(), c.getDob(), c.getGender().name(), c.getPan(),
                c.getStatus().name());
    }

    @Override
    public String toString() {
        return "KycProfileResponse[customerId=" + customerId + ", status=" + status + "]";
    }
}
