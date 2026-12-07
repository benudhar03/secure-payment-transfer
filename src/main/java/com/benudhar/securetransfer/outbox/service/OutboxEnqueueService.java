package com.benudhar.securetransfer.outbox.service;

import com.benudhar.securetransfer.kafka.event.TransferCompletedEvent;
import com.benudhar.securetransfer.outbox.entity.OutboxEvent;
import com.benudhar.securetransfer.outbox.repository.OutboxEventRepository;
import com.benudhar.securetransfer.transfer.dto.Transfer;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class OutboxEnqueueService {
    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;
    private final String transferTopic;

    public OutboxEnqueueService(OutboxEventRepository repository, ObjectMapper objectMapper,
                                @Value("${app.kafka.topics.transfer-events}") String transferTopic) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.transferTopic = transferTopic;
    }

    // This joins TransferService's database transaction: transfer, ledger and event commit together.
    @Transactional
    public void enqueueTransferCompleted(Transfer transfer) {
        Instant now = Instant.now();
        UUID eventId = UUID.randomUUID();
        TransferCompletedEvent event = new TransferCompletedEvent(
                eventId, "TRANSFER_COMPLETED", 1, now, transfer.getId(),
                transfer.getFromAccountId(), transfer.getToAccountId(),
                transfer.getAmount(), transfer.getCurrency(), transfer.getStatus().name());
        var payload = objectMapper.valueToTree(event);
        repository.save(new OutboxEvent(eventId, "TRANSFER", transfer.getId().toString(),
                event.eventType(), transferTopic, transfer.getId().toString(), payload, now));
    }
}
