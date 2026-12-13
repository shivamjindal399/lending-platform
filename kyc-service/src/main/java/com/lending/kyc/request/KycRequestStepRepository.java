package com.lending.kyc.request;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KycRequestStepRepository extends JpaRepository<KycRequestStep, Long> {

    List<KycRequestStep> findByRequestIdOrderByIdAsc(String requestId);
}
