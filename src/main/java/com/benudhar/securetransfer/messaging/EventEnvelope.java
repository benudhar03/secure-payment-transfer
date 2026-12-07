package com.benudhar.securetransfer.messaging;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Standard wrapper for every event on every topic. Consumers use eventId to ignore duplicates
 * (Kafka delivers at least once), eventType to route, and schemaVersion to evolve the payload.
 */
public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        String aggregateType,
        String aggregateId,
        Instant occurredAt,
        int schemaVersion,
        T payload) {

    private static final int CURRENT_SCHEMA_VERSION = 1;

    public EventEnvelope {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(aggregateId, "aggregateId");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }

    public static <T> EventEnvelope<T> of(String eventType, String aggregateType,
                                          String aggregateId, T payload) {
        return new EventEnvelope<>(UUID.randomUUID(), eventType, aggregateType, aggregateId,
                Instant.now(), CURRENT_SCHEMA_VERSION, payload);
    }
}