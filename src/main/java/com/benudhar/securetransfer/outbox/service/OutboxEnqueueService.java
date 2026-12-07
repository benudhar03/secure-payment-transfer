
package com.benudhar.securetransfer.outbox.service;

import com.benudhar.securetransfer.kafka.event.TransferCompletedEvent;
import com.benudhar.securetransfer.outbox.entity.OutboxEvent;
import com.benudhar.securetransfer.outbox.repository.OutboxEventRepository;
import com.benudhar.securetransfer.transfer.dto.Transfer;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Propagation.MANDATORY is important here.
 *
 * It means:
 * - If a transaction already exists, join that transaction.
 * - If no transaction exists, throw an exception.
 * - It will never create an independent transaction.
 * **/
@Service
public class OutboxEnqueueService {

    private static final String AGGREGATE_TYPE = "TRANSFER";
    private static final String EVENT_TYPE = "TRANSFER_COMPLETED";
    private static final int EVENT_VERSION = 1;

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public OutboxEnqueueService(
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueTransferCompleted(Transfer transfer) {

        UUID eventId = UUID.randomUUID();

        // Build the immutable integration event.
        TransferCompletedEvent event = new TransferCompletedEvent(
                eventId,
                EVENT_TYPE,
                EVENT_VERSION,
                transfer.getCreatedAt(),
                transfer.getId(),
                transfer.getFromAccountId(),
                transfer.getToAccountId(),
                transfer.getAmount(),
                transfer.getCurrency(),
                transfer.getStatus().name()
        );

        // Persist the event using the same ID as the outbox record.
        OutboxEvent outboxEvent = new OutboxEvent(
                eventId,
                AGGREGATE_TYPE,
                transfer.getId(),
                EVENT_TYPE,
                objectMapper.valueToTree(event)
        );

        outboxEventRepository.save(outboxEvent);
    }
}
