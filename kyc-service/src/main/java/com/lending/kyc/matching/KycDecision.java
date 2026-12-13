package com.lending.kyc.matching;

import com.lending.kyc.request.KycStatus;

/**
 * The decision rule, kept pure so it is easy to test and explain:
 *   no record            -> REJECTED (CKYC_NOT_FOUND)
 *   DOB differs          -> REJECTED (DOB_MISMATCH)   exact match required
 *   name below threshold -> REJECTED (NAME_MISMATCH)  fuzzy, threshold from config
 *   otherwise            -> VERIFIED
 * Registry errors never reach here: they end as FAILED in the processor.
 */
public record KycDecision(KycStatus status, String failureCode, String failureReason) {

    public static KycDecision notFound() {
        return new KycDecision(KycStatus.REJECTED, "CKYC_NOT_FOUND", "No CKYC record exists for this PAN");
    }

    public static KycDecision decide(MatchResult match) {
        if (!match.dobMatch()) {
            return new KycDecision(KycStatus.REJECTED, "DOB_MISMATCH",
                    "Date of birth does not match the CKYC record");
        }
        if (match.nameScore() < match.nameThreshold()) {
            return new KycDecision(KycStatus.REJECTED, "NAME_MISMATCH",
                    "Name does not match the CKYC record (score " + match.nameScore()
                            + " < " + match.nameThreshold() + ")");
        }
        return new KycDecision(KycStatus.VERIFIED, null, null);
    }
}
