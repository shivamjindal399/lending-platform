package com.lending.customer.customer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CustomerStatusTest {

    @Test
    void happyPathTransitions() {
        assertThat(CustomerStatus.REGISTERED.canMoveTo(CustomerStatus.KYC_PENDING)).isTrue();
        assertThat(CustomerStatus.KYC_PENDING.canMoveTo(CustomerStatus.KYC_VERIFIED)).isTrue();
        assertThat(CustomerStatus.KYC_PENDING.canMoveTo(CustomerStatus.KYC_REJECTED)).isTrue();
    }

    @Test
    void retryPaths() {
        assertThat(CustomerStatus.KYC_REJECTED.canMoveTo(CustomerStatus.KYC_PENDING)).isTrue();
        assertThat(CustomerStatus.KYC_PENDING.canMoveTo(CustomerStatus.REGISTERED)).as("technical failure").isTrue();
    }

    @Test
    void illegalTransitions() {
        assertThat(CustomerStatus.REGISTERED.canMoveTo(CustomerStatus.KYC_VERIFIED)).as("must go through KYC").isFalse();
        assertThat(CustomerStatus.KYC_VERIFIED.canMoveTo(CustomerStatus.KYC_REJECTED)).as("verified is final").isFalse();
        assertThat(CustomerStatus.KYC_VERIFIED.canMoveTo(CustomerStatus.REGISTERED)).isFalse();
    }

    @Test
    void kycFieldsLockedDuringAndAfterKyc() {
        assertThat(CustomerStatus.REGISTERED.kycFieldsLocked()).isFalse();
        assertThat(CustomerStatus.KYC_REJECTED.kycFieldsLocked()).as("user may fix data and retry").isFalse();
        assertThat(CustomerStatus.KYC_PENDING.kycFieldsLocked()).isTrue();
        assertThat(CustomerStatus.KYC_VERIFIED.kycFieldsLocked()).isTrue();
    }
}
