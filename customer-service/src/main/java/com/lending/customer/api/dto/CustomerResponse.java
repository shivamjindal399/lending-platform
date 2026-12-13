package com.lending.customer.api.dto;

import com.lending.common.pii.PiiMasker;
import com.lending.customer.address.CustomerAddress;
import com.lending.customer.customer.Customer;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Customer profile as seen by the BFF / the customer. PAN is always masked (XXXXX1234X). */
public record CustomerResponse(
        String customerId,
        String userId,
        String mobile,
        String fullName,
        LocalDate dob,
        String gender,
        String email,
        String pan,
        String status,
        Instant kycVerifiedAt,
        List<AddressResponse> addresses,
        long version,
        Instant createdAt,
        Instant updatedAt) {

    public static CustomerResponse from(Customer c, List<CustomerAddress> addresses) {
        return new CustomerResponse(c.getId(), c.getUserId(), c.getMobile(), c.getFullName(), c.getDob(),
                c.getGender().name(), c.getEmail(), PiiMasker.maskPan(c.getPan()), c.getStatus().name(),
                c.getKycVerifiedAt(), addresses.stream().map(AddressResponse::from).toList(), c.getVersion(),
                c.getCreatedAt(), c.getUpdatedAt());
    }
}
