package com.benudhar.securetransfer.outbox.service;

import com.benudhar.securetransfer.outbox.entity.OutboxEvent;
import com.benudhar.securetransfer.outbox.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class OutboxDeliveryService {
    private final OutboxEventRepository repository;

    public OutboxDeliveryService(OutboxEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void published(UUID id) {
        repository.findById(id).ifPresent(event -> event.markPublished(Instant.now()));
    }

    @Transactional
    public void retry(UUID id, int attempts, Throwable failure) {
        repository.findById(id).ifPresent(event -> {
            long delaySeconds = Math.min(300L, 1L << Math.min(attempts, 8));
            String message = failure.getClass().getSimpleName() + ": " + failure.getMessage();
            event.markForRetry(Instant.now().plusSeconds(delaySeconds), message);
        });
    }
}
