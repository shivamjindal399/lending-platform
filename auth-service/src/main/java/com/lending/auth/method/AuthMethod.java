package com.lending.auth.method;

/**
 * Strategy for one login method (MOBILE_OTP today; EMAIL_OTP, MPIN, BIOMETRIC, SSO later).
 *
 * The core flow (find/create user, create session, issue tokens) lives in AuthFlowService and
 * never changes. A new method only implements these two steps and becomes a Spring bean.
 */
public interface AuthMethod {

    /** Value of the authType parameter that selects this method, e.g. "MOBILE_OTP". */
    String type();

    /** Step 1: start the login, e.g. send an OTP. Methods without a first step (MPIN) return a no-op result. */
    InitiateResult initiate(AuthRequest request);

    /** Step 2: check what the user supplied. Returns the proven identity or throws ApiException. */
    VerifiedIdentity verify(AuthRequest request);
}
