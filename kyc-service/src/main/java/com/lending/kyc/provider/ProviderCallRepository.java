package com.lending.kyc.provider;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderCallRepository extends JpaRepository<ProviderCall, Long> {

    long countByRequestId(String requestId);
}
