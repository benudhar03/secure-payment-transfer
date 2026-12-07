package com.benudhar.securetransfer.outbox.repository;

import com.benudhar.securetransfer.outbox.entity.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    // SKIP LOCKED allows multiple application instances to claim different rows safely.
    @Query(value = """
            SELECT *
            FROM outbox_events
            WHERE (status = 'NEW' AND next_attempt_at <= CURRENT_TIMESTAMP)
               OR (status = 'PROCESSING' AND locked_until < CURRENT_TIMESTAMP)
            ORDER BY created_at
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> findClaimableBatch(@Param("batchSize") int batchSize);
}
