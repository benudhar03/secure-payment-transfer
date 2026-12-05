package com.benudhar.securetransfer.webhook.dto;

import java.time.Instant;

public record WebhookAcknowledgement(
        String eventId,
        String status,
        String message,
        Instant receivedAt
) {
}