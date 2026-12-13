package com.lending.auth.method;

/** Identity kinds. Stored as VARCHAR, so a new kind is a new constant, not a schema change. */
public final class IdentityTypes {

    public static final String MOBILE = "MOBILE";
    public static final String EMAIL = "EMAIL";

    private IdentityTypes() {
    }
}
