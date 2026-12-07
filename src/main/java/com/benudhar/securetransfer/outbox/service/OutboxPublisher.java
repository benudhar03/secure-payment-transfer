package com.benudhar.securetransfer.outbox.service;

import com.benudhar.securetransfer.outbox.entity.OutboxEvent;
import org.springframework.kafka.core.KafkaTemplate;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class OutboxPublisher {
    private final OutboxClaimService claimService;
    private final OutboxDeliveryService deliveryService;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public OutboxPublisher(OutboxClaimService claimService, OutboxDeliveryService deliveryService,
                           KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.claimService = claimService;
        this.deliveryService = deliveryService;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    // Publishing is deliberately outside the database transaction; a crash can cause redelivery.
    @Scheduled(fixedDelayString = "${app.kafka.outbox.poll-interval-ms:1000}")
    public void publishPendingEvents() {
        for (OutboxEvent event : claimService.claim(50, 60)) {
            try {
                kafkaTemplate.send(event.getTopicName(), event.getMessageKey(),
                                objectMapper.writeValueAsString(event.getPayload()))
                        .get(10, TimeUnit.SECONDS);
                deliveryService.published(event.getId());
            } catch (Exception exception) {
                deliveryService.retry(event.getId(), event.getAttempts(), exception);
            }
        }
    }
}
