package com.lending.kyc.outbox;

import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Writes events into the outbox. MANDATORY: must be part of the transaction that changes KYC state. */
@Service
public class OutboxService {

    private final OutboxEventRepository repository;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public OutboxService(OutboxEventRepository repository, JsonMapper jsonMapper, Clock clock) {
        this.repository = repository;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void customerStatusChanged(String customerId, String status, String reason,
                                      CustomerStatusEvent.KycAddress kycAddress) {
        String eventId = UUID.randomUUID().toString();
        CustomerStatusEvent event = new CustomerStatusEvent(status, eventId, reason, kycAddress);
        repository.save(new OutboxEvent(eventId, "CUSTOMER", customerId, "CUSTOMER_STATUS_CHANGED",
                jsonMapper.writeValueAsString(event), clock.instant()));
    }
}
