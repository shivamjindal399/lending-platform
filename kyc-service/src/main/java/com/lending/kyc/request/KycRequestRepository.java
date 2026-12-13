package com.lending.kyc.request;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface KycRequestRepository extends JpaRepository<KycRequest, String> {

    /** "Current effective result" = newest attempt, served by idx_kyc_customer_latest. */
    Optional<KycRequest> findFirstByCustomerIdOrderByCreatedAtDesc(String customerId);

    List<KycRequest> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    boolean existsByCustomerIdAndStatus(String customerId, KycStatus status);

    List<KycRequest> findByStatusAndUpdatedAtBefore(KycStatus status, Instant before);

    /** Heartbeat while a request is being processed, so recovery does not pick it up. */
    @Modifying
    @Transactional
    @Query("update KycRequest r set r.updatedAt = :now where r.id = :id and r.status = com.lending.kyc.request.KycStatus.IN_PROGRESS")
    int touch(@Param("id") String id, @Param("now") Instant now);
}
