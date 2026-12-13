package com.lending.mock.cersai;

import java.util.List;

/** One canned registry entry. behaviour = FOUND | NOT_FOUND | TIMEOUT | ERROR | FLAKY. */
public record CkycRecord(
        String behaviour,
        String ckycNumber,
        String fullName,
        String dob,
        String gender,
        String photoRef,
        List<Address> addresses) {

    public record Address(String type, String line1, String line2, String city, String state, String pincode) {
    }
}
