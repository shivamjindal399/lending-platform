package com.lending.kyc.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lending.kyc.customer.CustomerCallException;
import com.lending.kyc.customer.CustomerClient;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class OutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");

    private final OutboxEventRepository repository = mock(OutboxEventRepository.class);
    private final CustomerClient customerClient = mock(CustomerClient.class);
    private final OutboxRelay relay = new OutboxRelay(repository, customerClient, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void deliversAndMarksSent() {
        OutboxEvent event = event("e1", "c1");
        when(repository.findTop100ByStatusOrderByCreatedAtAsc("PENDING")).thenReturn(List.of(event));

        relay.relayNow();

        verify(customerClient).updateStatus("c1", "{}");
        assertThat(event.getStatus()).isEqualTo("SENT");
    }

    @Test
    void failureBlocksLaterEventsOfTheSameCustomerOnly() {
        OutboxEvent pending = event("e1", "c1");
        OutboxEvent verified = event("e2", "c1");
        OutboxEvent otherCustomer = event("e3", "c2");
        when(repository.findTop100ByStatusOrderByCreatedAtAsc("PENDING"))
                .thenReturn(List.of(pending, verified, otherCustomer));
        doThrow(new CustomerCallException("down", true)).when(customerClient).updateStatus(eq("c1"), anyString());

        relay.relayNow();

        assertThat(pending.getStatus()).isEqualTo("PENDING");
        assertThat(pending.getAttempts()).isEqualTo(1);
        assertThat(verified.getAttempts()).as("must wait for e1, to keep order").isZero();
        assertThat(otherCustomer.getStatus()).isEqualTo("SENT");
    }

    @Test
    void permanentRejectionIsParkedAsDead() {
        OutboxEvent event = event("e1", "c1");
        when(repository.findTop100ByStatusOrderByCreatedAtAsc("PENDING")).thenReturn(List.of(event));
        doThrow(new CustomerCallException("409 INVALID_STATUS_TRANSITION", false))
                .when(customerClient).updateStatus(eq("c1"), anyString());

        relay.relayNow();

        assertThat(event.getStatus()).isEqualTo("DEAD");
    }

    @Test
    void eventWaitingForItsRetryTimeIsSkipped() {
        OutboxEvent event = event("e1", "c1");
        event.scheduleRetry("earlier failure", NOW);
        when(repository.findTop100ByStatusOrderByCreatedAtAsc("PENDING")).thenReturn(List.of(event));

        relay.relayNow();

        verify(customerClient, never()).updateStatus(anyString(), anyString());
    }

    private static OutboxEvent event(String id, String customerId) {
        return new OutboxEvent(id, "CUSTOMER", customerId, "CUSTOMER_STATUS_CHANGED", "{}", NOW);
    }
}
