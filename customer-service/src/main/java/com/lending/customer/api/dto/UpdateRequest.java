package com.lending.customer.api.dto;

import com.lending.customer.customer.Gender;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;

/**
 * Partial update: null means "leave as is".
 * version (optional) = the version the client last read; a mismatch gives 409 instead of
 * silently overwriting someone else's change.
 */
public record UpdateRequest(
        @Pattern(regexp = Patterns.NAME, message = "must contain only letters, spaces, . ' -") String fullName,
        @Past LocalDate dob,
        Gender gender,
        @Pattern(regexp = Patterns.EMAIL, message = "must be a valid email address") String email,
        @Pattern(regexp = Patterns.PAN, message = "must match AAAAA9999A") String pan,
        @Valid AddressRequest currentAddress,
        @Valid AddressRequest permanentAddress,
        Long version) {

    public boolean touchesKycFields() {
        return fullName != null || dob != null || pan != null;
    }

    @Override
    public String toString() {
        return "UpdateRequest[version=" + version + "]";
    }
}
