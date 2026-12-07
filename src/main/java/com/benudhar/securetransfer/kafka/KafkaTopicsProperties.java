package com.benudhar.securetransfer.kafka;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.kafka")
public record KafkaTopicsProperties(
        @DefaultValue Topics topics,
        @DefaultValue("3") int partitions,
        @DefaultValue("1") short replicas) {

    public record Topics(
            @DefaultValue("payments.events.v1") String paymentEvents,
            @DefaultValue("transfers.events.v1") String transferEvents,
            @DefaultValue("webhooks.events.v1") String webhookEvents) {}
}