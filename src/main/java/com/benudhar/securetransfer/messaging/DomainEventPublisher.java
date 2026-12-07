package com.benudhar.securetransfer.messaging;

import java.util.concurrent.CompletableFuture;

/** Port for publishing events, so business code does not depend on Kafka classes. */
public interface DomainEventPublisher {

    /**
     * @param key the aggregate id (for example the paymentId). Records with the same key go to the
     *            same partition, so events for one payment are consumed in order.
     */
    CompletableFuture<Void> publish(String topic, String key, EventEnvelope<?> event);
}