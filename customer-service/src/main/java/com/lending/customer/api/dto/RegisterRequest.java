package com.lending.customer.api.dto;

import com.lending.customer.customer.Gender;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;

/** The mobile is NOT here on purpose: it comes from the verified Auth identity (X-User-Mobile). */
public record RegisterRequest(
        @NotBlank @Pattern(regexp = Patterns.NAME, message = "must contain only letters, spaces, . ' -") String fullName,
        @NotNull @Past LocalDate dob,
        @NotNull Gender gender,
        @NotBlank @Pattern(regexp = Patterns.EMAIL, message = "must be a valid email address") String email,
        @NotBlank @Pattern(regexp = Patterns.PAN, message = "must match AAAAA9999A") String pan,
        @NotNull @Valid AddressRequest currentAddress,
        @Valid AddressRequest permanentAddress) {

    @Override
    public String toString() {
        return "RegisterRequest[fullName=***, dob=***, pan=***]";
    }
}
