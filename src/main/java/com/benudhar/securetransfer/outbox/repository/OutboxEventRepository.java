package com.benudhar.securetransfer.outbox.repository;

import com.benudhar.securetransfer.outbox.entity.OutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;



public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Recover events whose publisher may have crashed while processing them.
     */
    @Modifying
    @Query(value = """
            UPDATE outbox_events
               SET status = 'PENDING',
                   locked_at = NULL
             WHERE status = 'PROCESSING'
               AND locked_at < :staleBefore
            """, nativeQuery = true)
    int releaseStaleEvents(@Param("staleBefore") Instant staleBefore);

    /**
     * Claim eligible events without blocking other publisher instances.
     * The caller must execute this query inside a transaction.
     */
    @Query(value = """
            SELECT *
              FROM outbox_events
             WHERE status = 'PENDING'
               AND next_attempt_at <= :now
             ORDER BY created_at, id
             LIMIT :batchSize
             FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> findPendingForUpdate(
            @Param("now") Instant now,
            @Param("batchSize") int batchSize
    );
}
