package com.lending.auth.audit;

import com.lending.auth.method.ClientInfo;
import com.lending.common.web.RequestIds;
import java.time.Clock;
import org.springframework.stereotype.Service;

/**
 * Writes audit rows inside the caller's transaction. Failure paths are audited too:
 * the OTP verify transaction is configured not to roll back on ApiException, so a
 * "wrong OTP" row survives even though the request ends in an error.
 */
@Service
public class AuditService {

    private final AuthAuditEventRepository repository;
    private final Clock clock;

    public AuditService(AuthAuditEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Starts an audit entry; finish it with {@link Entry#save()}. */
    public Entry event(AuditEventType type) {
        return new Entry(new AuthAuditEvent(type, clock.instant()).requestId(RequestIds.current()));
    }

    /** Small fluent builder so call sites read like a sentence. */
    public final class Entry {

        private final AuthAuditEvent event;

        private Entry(AuthAuditEvent event) {
            this.event = event;
        }

        public Entry authType(String value) { event.authType(value); return this; }
        public Entry identity(String type, String value) { event.identity(type, value); return this; }
        public Entry userId(String value) { event.userId(value); return this; }
        public Entry challengeId(String value) { event.challengeId(value); return this; }
        public Entry sessionId(String value) { event.sessionId(value); return this; }
        public Entry reason(String value) { event.reason(value); return this; }

        public Entry client(ClientInfo client) {
            if (client != null) {
                event.client(client.ipAddress(), client.userAgent());
            }
            return this;
        }

        public void save() {
            repository.save(event);
        }
    }
}
