package com.lending.kyc.outbox;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, String> {

    /** Oldest first, so events of one customer are delivered in the order they happened. */
    List<OutboxEvent> findTop100ByStatusOrderByCreatedAtAsc(String status);

    List<OutboxEvent> findByAggregateIdOrderByCreatedAtAsc(String aggregateId);
}
