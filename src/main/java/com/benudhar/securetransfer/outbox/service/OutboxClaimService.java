package com.benudhar.securetransfer.outbox.service;

import com.benudhar.securetransfer.outbox.entity.OutboxEvent;
import com.benudhar.securetransfer.outbox.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class OutboxClaimService {
    private final OutboxEventRepository repository;

    public OutboxClaimService(OutboxEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public List<OutboxEvent> claim(int batchSize, int leaseSeconds) {
        List<OutboxEvent> events = repository.findClaimableBatch(batchSize);
        Instant lockedUntil = Instant.now().plusSeconds(leaseSeconds);
        events.forEach(event -> event.markProcessing(lockedUntil));
        return events;
    }
}
