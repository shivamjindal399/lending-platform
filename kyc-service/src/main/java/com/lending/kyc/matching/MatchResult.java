package com.lending.kyc.matching;

import java.util.Map;

public record MatchResult(double nameScore, boolean dobMatch, double nameThreshold) {

    /** Stored as JSON in kyc_results.match_scores. */
    public Map<String, Object> asScores() {
        return Map.of("name", nameScore, "dob", dobMatch ? 1.0 : 0.0, "nameThreshold", nameThreshold);
    }
}
