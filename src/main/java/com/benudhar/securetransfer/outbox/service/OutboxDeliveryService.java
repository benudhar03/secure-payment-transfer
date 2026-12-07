
package com.benudhar.securetransfer.outbox.service;

import com.benudhar.securetransfer.outbox.entity.OutboxEvent;
import com.benudhar.securetransfer.outbox.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class OutboxDeliveryService {

    private final OutboxEventRepository outboxEventRepository;

    public OutboxDeliveryService(OutboxEventRepository outboxEventRepository) {
        this.outboxEventRepository = outboxEventRepository;
    }

    @Transactional
    public void markPublished(UUID eventId) {
        OutboxEvent event = findEvent(eventId);

        event.markPublished();
    }

    @Transactional
    public void scheduleRetry(UUID eventId, Throwable failure) {
        OutboxEvent event = findEvent(eventId);

        long retryDelaySeconds = calculateRetryDelay(event.getAttempts());

        Instant nextAttemptAt = Instant.now().plusSeconds(retryDelaySeconds);

        String errorMessage = failure == null
                ? "Unknown Kafka publishing failure"
                : failure.getMessage();

        event.scheduleRetry(nextAttemptAt, errorMessage);
    }

    private OutboxEvent findEvent(UUID eventId) {
        return outboxEventRepository.findById(eventId)
                .orElseThrow(() ->
                        new IllegalStateException("Outbox event not found: " + eventId));
    }

    private long calculateRetryDelay(int attempts) {
        int exponent = Math.min(Math.max(attempts - 1, 0), 8);
        return Math.min(256L, 1L << exponent);
    }
}
