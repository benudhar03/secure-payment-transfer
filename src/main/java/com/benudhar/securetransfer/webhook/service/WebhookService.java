package com.benudhar.securetransfer.webhook.service;


import com.benudhar.securetransfer.payment.service.PaymentService;
import com.benudhar.securetransfer.payment.service.ProviderPaymentEventHandler;
import com.benudhar.securetransfer.webhook.dto.WebhookAcknowledgement;
import com.benudhar.securetransfer.webhook.entity.WebhookEvent;
import com.benudhar.securetransfer.webhook.enums.WebhookEventRequest;
import com.benudhar.securetransfer.webhook.enums.WebhookEventStatus;
import com.benudhar.securetransfer.webhook.repository.WebhookEventRepository;
import com.benudhar.securetransfer.webhook.verifier.WebhookSignatureVerifier;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookService {

    private final WebhookEventRepository webhookEventRepository;
    private final WebhookSignatureVerifier signatureVerifier;
    private final ProviderPaymentEventHandler paymentEventHandler;
    private final ObjectMapper objectMapper;

    /**
     * Processes an incoming webhook from an external payment provider.
     */
    @Transactional
    public WebhookAcknowledgement processWebhook(
            String provider, String signature, String timestamp, String rawPayload) {

        // 1. Verify the webhook signature before trusting the payload.
        signatureVerifier.verify(provider, signature, timestamp, rawPayload);

        // 2. Convert the provider payload into our internal event model.
        WebhookEventRequest event = parsePayload(rawPayload);

        validateEvent(event);

        // 3. Prevent duplicate webhook processing.
        if (webhookEventRepository.existsByProviderAndEventId(provider, event.eventId())) {
            log.info("Duplicate webhook received. Provider={}, EventId={}", provider, event.eventId());

            return acknowledgement(
                    event.eventId(),
                    "DUPLICATE",
                    "Webhook event has already been processed"
            );
        }

        // 4. Persist the incoming event.
        WebhookEvent webhookEvent = WebhookEvent.builder()
                .provider(provider)
                .eventId(event.eventId())
                .eventType(event.eventType())
                .paymentReference(event.paymentReference())
                .status(WebhookEventStatus.RECEIVED)
                .receivedAt(Instant.now())
                .build();

        webhookEventRepository.save(webhookEvent);

        // 5. Apply the business operation to the corresponding payment.
        paymentEventHandler.processProviderEvent(event);

        // 6. Mark the webhook event as successfully processed.
        webhookEvent.setStatus(WebhookEventStatus.PROCESSED);
        webhookEvent.setProcessedAt(Instant.now());

        webhookEventRepository.save(webhookEvent);

        log.info("Webhook processed successfully. Provider={}, EventId={}", provider, event.eventId());

        return acknowledgement(event.eventId(), "PROCESSED", "Webhook processed successfully"
        );
    }

    private WebhookEventRequest parsePayload(String rawPayload) {
        try {
            return objectMapper.readValue(rawPayload, WebhookEventRequest.class
            );
        } catch (Exception exception) {
            throw new IllegalArgumentException(
                    "Invalid webhook payload", exception
            );
        }
    }

    private void validateEvent(WebhookEventRequest event) {

        if (event.eventId() == null || event.eventId().isBlank()) {
            throw new IllegalArgumentException("Event ID is required");
        }
        if (event.eventType() == null) {
            throw new IllegalArgumentException("Event type is required");
        }
        if (event.paymentReference() == null
                || event.paymentReference().isBlank()) {
            throw new IllegalArgumentException(
                    "Payment reference is required"
            );
        }
    }

    private WebhookAcknowledgement acknowledgement(
            String eventId,
            String status,
            String message) {

        return new WebhookAcknowledgement(
                eventId,
                status,
                message,
                Instant.now()
        );
    }
}