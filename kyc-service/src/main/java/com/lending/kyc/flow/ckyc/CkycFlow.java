package com.lending.kyc.flow.ckyc;

import com.lending.kyc.customer.CustomerProfile;
import com.lending.kyc.flow.KycContext;
import com.lending.kyc.flow.KycFlow;
import com.lending.kyc.flow.KycOutcome;
import com.lending.kyc.matching.KycDecision;
import com.lending.kyc.matching.MatchResult;
import com.lending.kyc.matching.NameMatcher;
import com.lending.kyc.provider.StepRunner;
import java.util.List;
import org.springframework.stereotype.Component;

/** CKYC: SEARCH (PAN + DOB) -> DOWNLOAD (record) -> MATCH (name fuzzy, DOB exact) -> decision. */
@Component
public class CkycFlow implements KycFlow {

    public static final String TYPE = "CKYC";

    private final CersaiClient cersai;
    private final StepRunner steps;
    private final NameMatcher nameMatcher;

    public CkycFlow(CersaiClient cersai, StepRunner steps, NameMatcher nameMatcher) {
        this.cersai = cersai;
        this.steps = steps;
        this.nameMatcher = nameMatcher;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public KycOutcome execute(KycContext ctx) {
        String id = ctx.requestId();
        CustomerProfile customer = ctx.customer();

        CersaiClient.SearchResult search = steps.runWithRetry(id, "SEARCH", ctx.settings(),
                () -> cersai.search(id, customer.pan(), customer.dob()));
        if (!search.found()) {
            KycDecision notFound = KycDecision.notFound();
            return new KycOutcome(notFound.status(), notFound.failureCode(), notFound.failureReason(),
                    null, null, null, null, List.of());
        }

        CersaiClient.CkycRecord record = steps.runWithRetry(id, "DOWNLOAD", ctx.settings(),
                () -> cersai.download(id, search.ckycNumber()));

        MatchResult match = steps.runOnce(id, "MATCH", () -> new MatchResult(
                nameMatcher.score(customer.fullName(), record.fullName()),
                customer.dob().equals(record.dob()),
                ctx.settings().nameMatchThreshold()));
        KycDecision decision = KycDecision.decide(match);

        return new KycOutcome(decision.status(), decision.failureCode(), decision.failureReason(),
                record.ckycNumber(), match.asScores(), record, kycAddress(record),
                record.photoRef() == null ? List.of() : List.of(new KycOutcome.Document("PHOTO", record.photoRef())));
    }

    /** The registry's permanent address (else the first one) becomes the customer's KYC address. */
    private static KycOutcome.VerifiedAddress kycAddress(CersaiClient.CkycRecord record) {
        if (record.addresses() == null || record.addresses().isEmpty()) {
            return null;
        }
        CersaiClient.CkycAddress a = record.addresses().stream()
                .filter(x -> "PERMANENT".equals(x.type())).findFirst().orElse(record.addresses().getFirst());
        return new KycOutcome.VerifiedAddress("CKYC", a.line1(), a.line2(), a.city(), a.state(), a.pincode());
    }
}
