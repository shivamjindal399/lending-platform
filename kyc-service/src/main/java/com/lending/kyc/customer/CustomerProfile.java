package com.lending.kyc.customer;

import java.time.LocalDate;

/** What KYC needs from Customer Service. Held in memory only; never stored in kyc_db in plain text. */
public record CustomerProfile(String customerId, String fullName, LocalDate dob, String gender, String pan,
                              String status) {

    @Override
    public String toString() {
        return "CustomerProfile[customerId=" + customerId + ", status=" + status + "]";
    }
}
