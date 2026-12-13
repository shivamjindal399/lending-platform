package com.lending.customer.api.dto;

import com.lending.customer.address.CustomerAddress;

public record AddressResponse(String type, String source, String line1, String line2, String city, String state,
                              String pincode) {

    public static AddressResponse from(CustomerAddress a) {
        return new AddressResponse(a.getAddressType().name(), a.getSource(), a.getLine1(), a.getLine2(),
                a.getCity(), a.getState(), a.getPincode());
    }
}
