package com.lending.kyc.flow;

import com.lending.kyc.customer.CustomerProfile;
import com.lending.kyc.provider.KycSettings;

public record KycContext(String requestId, CustomerProfile customer, KycSettings settings) {
}
