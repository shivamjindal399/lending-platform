package com.lending.common.pii;

/** Masking helpers for showing PII in API responses and (if ever needed) in logs. */
public final class PiiMasker {

    private PiiMasker() {
    }

    /** ABCDE1234F -> XXXXX1234X (keeps the 4 digits only, as the brief asks). */
    public static String maskPan(String pan) {
        if (pan == null || pan.length() != 10) {
            return pan == null ? null : "XXXXXXXXXX";
        }
        return "XXXXX" + pan.substring(5, 9) + "X";
    }

    /** 9876543210 -> XXXXXX3210 */
    public static String maskMobile(String mobile) {
        if (mobile == null || mobile.length() < 4) {
            return mobile == null ? null : "XXXX";
        }
        return "X".repeat(mobile.length() - 4) + mobile.substring(mobile.length() - 4);
    }

    /** john.doe@mail.com -> j*******@mail.com */
    public static String maskEmail(String email) {
        if (email == null) {
            return null;
        }
        int at = email.indexOf('@');
        if (at <= 1) {
            return "***" + (at >= 0 ? email.substring(at) : "");
        }
        return email.charAt(0) + "*".repeat(at - 1) + email.substring(at);
    }
}
