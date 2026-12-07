package com.benudhar.securetransfer.kafka.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Immutable integration event published after an internal transfer commits. */
public record TransferCompletedEvent(
        UUID eventId,
        String eventType,
        int eventVersion,
        Instant occurredAt,
        UUID transferId,
        Long fromAccountId,
        Long toAccountId,
        BigDecimal amount,
        String currency,
        String status
) {
}
