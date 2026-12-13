package com.lending.kyc.outbox;

import com.lending.kyc.customer.CustomerCallException;
import com.lending.kyc.customer.CustomerClient;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Delivers outbox events to Customer Service: every second, and right after a KYC decision.
 *
 * - At-least-once: an event stays PENDING until Customer Service confirms it. Customer Service
 *   ignores an event id it has already applied, so a repeat is harmless.
 * - In order per customer: if an event of a customer fails or is waiting for its retry time,
 *   that customer's later events wait too (KYC_PENDING must land before KYC_VERIFIED).
 * - One relay at a time in this instance (lock). With several instances you would claim rows
 *   with SELECT ... FOR UPDATE SKIP LOCKED, or move to a broker (the outbox stays the same).
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository repository;
    private final CustomerClient customerClient;
    private final Clock clock;
    private final ReentrantLock lock = new ReentrantLock();

    public OutboxRelay(OutboxEventRepository repository, CustomerClient customerClient, Clock clock) {
        this.repository = repository;
        this.customerClient = customerClient;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${kyc.outbox.poll-interval:1s}")
    public void scheduledRelay() {
        relayNow();
    }

    public void relayNow() {
        if (!lock.tryLock()) {
            return; // another relay run is already in progress
        }
        try {
            List<OutboxEvent> pending = repository.findTop100ByStatusOrderByCreatedAtAsc(OutboxEvent.PENDING);
            Set<String> blockedCustomers = new HashSet<>();
            for (OutboxEvent event : pending) {
                if (blockedCustomers.contains(event.getAggregateId())) {
                    continue;
                }
                Instant now = clock.instant();
                if (!event.isDue(now)) {
                    blockedCustomers.add(event.getAggregateId());
                    continue;
                }
                deliver(event, now, blockedCustomers);
                repository.save(event);
            }
        } finally {
            lock.unlock();
        }
    }

    private void deliver(OutboxEvent event, Instant now, Set<String> blockedCustomers) {
        try {
            customerClient.updateStatus(event.getAggregateId(), event.getPayload());
            event.markSent(now);
            log.info("Outbox event {} delivered to customer-service", event.getId());
        } catch (CustomerCallException e) {
            blockedCustomers.add(event.getAggregateId());
            if (e.isRetryable()) {
                event.scheduleRetry(e.getMessage(), now);
                log.warn("Outbox event {} failed (attempt {}), will retry: {}", event.getId(), event.getAttempts(),
                        e.getMessage());
            } else {
                event.markDead(e.getMessage());
                log.error("Outbox event {} rejected permanently, parked as DEAD: {}", event.getId(), e.getMessage());
            }
        }
    }
}
