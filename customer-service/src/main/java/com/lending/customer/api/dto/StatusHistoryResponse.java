package com.lending.customer.api.dto;

import com.lending.customer.status.CustomerStatusHistory;
import java.time.Instant;

public record StatusHistoryResponse(String from, String to, String changedBy, String reason, Instant at) {

    public static StatusHistoryResponse from(CustomerStatusHistory h) {
        return new StatusHistoryResponse(h.getFromStatus() == null ? null : h.getFromStatus().name(),
                h.getToStatus().name(), h.getChangedBy(), h.getReason(), h.getCreatedAt());
    }
}
