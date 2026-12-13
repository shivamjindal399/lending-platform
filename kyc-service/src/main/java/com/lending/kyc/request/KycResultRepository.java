package com.lending.kyc.request;

import org.springframework.data.jpa.repository.JpaRepository;

public interface KycResultRepository extends JpaRepository<KycResult, String> {
}
