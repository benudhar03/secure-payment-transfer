package com.benudhar.securetransfer.webhook.enums;

import java.math.BigDecimal;

public record WebhookEventRequest(

        String eventId,
        WebhookEventType eventType,
        String paymentReference,
        BigDecimal amount,
        String currency,
        String externalTransactionId
) { }