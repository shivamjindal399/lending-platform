package com.lending.auth.method;

/** The identity a method has proven, e.g. (MOBILE, 9876543210). */
public record VerifiedIdentity(String identityType, String identityValue) {
}
