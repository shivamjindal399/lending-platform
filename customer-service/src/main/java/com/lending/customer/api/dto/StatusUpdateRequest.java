package com.lending.customer.api.dto;

import com.lending.customer.customer.CustomerStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Sent by the KYC Service (through its outbox).
 *
 * @param eventId    unique per event; a redelivered event with the same id is ignored
 * @param kycAddress address from the KYC registry, stored as type KYC when status is KYC_VERIFIED
 */
public record StatusUpdateRequest(
        @NotNull CustomerStatus status,
        @NotBlank @Size(max = 64) String eventId,
        @Size(max = 255) String reason,
        @Valid KycAddress kycAddress) {

    public record KycAddress(@NotBlank String source, @NotNull @Valid AddressRequest address) {
    }
}
