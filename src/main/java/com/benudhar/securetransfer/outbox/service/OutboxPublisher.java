
package com.benudhar.securetransfer.outbox.service;

import com.benudhar.securetransfer.outbox.entity.OutboxEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
public class OutboxPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxClaimService claimService;
    private final OutboxDeliveryService deliveryService;
    private final KafkaTemplate<String, String> kafkaTemplate;

    private final String transferEventsTopic;
    private final int batchSize;
    private final long processingTimeoutSeconds;

    public OutboxPublisher(
            OutboxClaimService claimService,
            OutboxDeliveryService deliveryService,
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${app.kafka.topics.transfer-events:transfers.events.v1}")
            String transferEventsTopic,
            @Value("${app.kafka.outbox.batch-size:50}")
            int batchSize,
            @Value("${app.kafka.outbox.processing-timeout-seconds:300}")
            long processingTimeoutSeconds
    ) {
        this.claimService = claimService;
        this.deliveryService = deliveryService;
        this.kafkaTemplate = kafkaTemplate;
        this.transferEventsTopic = transferEventsTopic;
        this.batchSize = batchSize;
        this.processingTimeoutSeconds = processingTimeoutSeconds;
    }

    /**
     * Polls the outbox independently of the transfer request lifecycle.
     */
    @Scheduled(fixedDelayString = "${app.kafka.outbox.poll-interval-ms:1000}")
    public void publishPendingEvents() {

        List<OutboxEvent> events;

        try {
            Instant staleBefore =
                    Instant.now().minusSeconds(processingTimeoutSeconds);

            events = claimService.claimPendingEvents(batchSize, staleBefore);

        } catch (Exception exception) {
            log.error("Unable to claim outbox events", exception);
            return;
        }

        for (OutboxEvent event : events) {
            publish(event);
        }
    }

    private void publish(OutboxEvent event) {
        try {
            String topic = resolveTopic(event);

            String messageKey = event.getAggregateId().toString();
            String payload = event.getPayload().toString();

            kafkaTemplate.send(topic, messageKey, payload)
                    .whenComplete((result, exception) -> {
                        if (exception == null) {
                            handleSuccess(event);
                        } else {
                            handleFailure(event, exception);
                        }
                    });

        } catch (Exception exception) {
            handleFailure(event, exception);
        }
    }

    private String resolveTopic(OutboxEvent event) {
        return switch (event.getEventType()) {
            case "TRANSFER_COMPLETED" -> transferEventsTopic;
            default -> throw new IllegalArgumentException(
                    "Unsupported outbox event type: " + event.getEventType());
        };
    }

    private void handleSuccess(OutboxEvent event) {
        try {
            deliveryService.markPublished(event.getId());

            log.info(
                    "Published outbox event. eventId={}, aggregateId={}",
                    event.getId(),
                    event.getAggregateId()
            );

        } catch (Exception exception) {
            // Leave the event PROCESSING. Stale-event recovery will retry it.
            log.error(
                    "Kafka accepted event but outbox status update failed. eventId={}",
                    event.getId(),
                    exception
            );
        }
    }

    private void handleFailure(OutboxEvent event, Throwable exception) {
        try {
            deliveryService.scheduleRetry(event.getId(), exception);

            log.warn(
                    "Outbox event publishing failed. eventId={}, attempts={}",
                    event.getId(),
                    event.getAttempts(),
                    exception
            );

        } catch (Exception persistenceException) {
            // If the retry update also fails, stale-event recovery will handle it.
            log.error(
                    "Unable to schedule outbox retry. eventId={}",
                    event.getId(),
                    persistenceException
            );
        }
    }
}
