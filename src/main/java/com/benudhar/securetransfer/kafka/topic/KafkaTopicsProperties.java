package com.benudhar.securetransfer.kafka.topic;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.kafka")
public record KafkaTopicsProperties(

        @DefaultValue("1")
        short replicas,

        @DefaultValue
        Topics topics,

        @DefaultValue
        TopicSettings topicSettings

) {

    public record Topics(

            @DefaultValue("payments.events.v1")
            String paymentEvents,

            @DefaultValue("transfers.events.v1")
            String transferEvents,

            @DefaultValue("webhooks.events.v1")
            String webhookEvents

    ) {
    }

    public record TopicSettings(

            @DefaultValue
            Topic payment,

            @DefaultValue
            Topic transfer,

            @DefaultValue
            Topic webhook

    ) {
    }

    public record Topic(

            @DefaultValue("3")
            int partitions
    ) {
    }
}