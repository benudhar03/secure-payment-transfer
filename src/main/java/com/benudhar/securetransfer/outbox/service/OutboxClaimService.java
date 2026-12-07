
package com.benudhar.securetransfer.outbox.service;

import com.benudhar.securetransfer.outbox.entity.OutboxEvent;
import com.benudhar.securetransfer.outbox.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class OutboxClaimService {

    private final OutboxEventRepository outboxEventRepository;

    public OutboxClaimService(OutboxEventRepository outboxEventRepository) {
        this.outboxEventRepository = outboxEventRepository;
    }

    @Transactional
    public List<OutboxEvent> claimPendingEvents(
            int batchSize,
            Instant staleBefore
    ) {
        if (batchSize <= 0) {
            throw new IllegalArgumentException("Batch size must be positive");
        }

        // Return events abandoned by a publisher that may have crashed.
        outboxEventRepository.releaseStaleEvents(staleBefore);

        List<OutboxEvent> events =
                outboxEventRepository.findPendingForUpdate(Instant.now(), batchSize);

        // The rows remain locked until this transaction commits.
        // The PROCESSING status prevents another poller from claiming them.
        events.forEach(OutboxEvent::markProcessing);

        return events;
    }
}
