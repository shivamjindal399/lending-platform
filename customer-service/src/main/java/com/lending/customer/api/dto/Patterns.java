package com.lending.customer.api.dto;

/** Validation rules from the brief, in one place. */
public final class Patterns {

    /** AAAAA9999A; lower case is accepted and upper-cased by the service. */
    public static final String PAN = "^[A-Za-z]{5}[0-9]{4}[A-Za-z]$";
    /** 6-digit Indian pincode, cannot start with 0. */
    public static final String PINCODE = "^[1-9][0-9]{5}$";
    /** something@domain.tld */
    public static final String EMAIL = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$";
    /** Letters, spaces, dots, apostrophes and hyphens; 2 to 100 characters. */
    public static final String NAME = "^[A-Za-z][A-Za-z .'-]{1,99}$";

    private Patterns() {
    }
}
