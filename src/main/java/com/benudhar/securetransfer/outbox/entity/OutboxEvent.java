package com.benudhar.securetransfer.outbox.entity;

import jakarta.persistence.*;
import com.fasterxml.jackson.databind.JsonNode;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_events", indexes = {
        @Index(name = "idx_outbox_status_next_attempt", columnList = "status,next_attempt_at,created_at")
})
public class OutboxEvent {

    @Id
    private UUID id;

    @Column(name = "aggregate_type", nullable = false, length = 80)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, length = 100)
    private String aggregateId;

    @Column(name = "event_type", nullable = false, length = 120)
    private String eventType;

    @Column(name = "topic_name", nullable = false, length = 200)
    private String topicName;

    @Column(name = "message_key", nullable = false, length = 200)
    private String messageKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private JsonNode payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxStatus status;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "last_error", length = 2000)
    private String lastError;

    protected OutboxEvent() { }

    public OutboxEvent(UUID id, String aggregateType, String aggregateId, String eventType,
                       String topicName, String messageKey, JsonNode payload, Instant now) {
        this.id = id;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.topicName = topicName;
        this.messageKey = messageKey;
        this.payload = payload;
        this.status = OutboxStatus.NEW;
        this.attempts = 0;
        this.createdAt = now;
        this.nextAttemptAt = now;
    }

    public void markProcessing(Instant lockedUntil) {
        this.status = OutboxStatus.PROCESSING;
        this.lockedUntil = lockedUntil;
        this.attempts++;
    }

    public void markPublished(Instant now) {
        this.status = OutboxStatus.PUBLISHED;
        this.publishedAt = now;
        this.lockedUntil = null;
        this.lastError = null;
    }

    public void markForRetry(Instant nextAttemptAt, String error) {
        this.status = OutboxStatus.NEW;
        this.nextAttemptAt = nextAttemptAt;
        this.lockedUntil = null;
        this.lastError = error == null ? "Unknown publishing error" : error.substring(0, Math.min(error.length(), 2000));
    }

    public UUID getId() { return id; }
    public String getTopicName() { return topicName; }
    public String getMessageKey() { return messageKey; }
    public JsonNode getPayload() { return payload; }
    public int getAttempts() { return attempts; }
}
