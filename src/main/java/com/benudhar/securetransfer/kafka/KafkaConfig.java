package com.benudhar.securetransfer.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

import java.time.Duration;

@Configuration
@EnableConfigurationProperties(KafkaTopicsProperties.class)
public class KafkaConfig {

    /**
     * Declares every topic the application uses. KafkaAdmin creates the missing ones at startup.
     * Each topic has a dead-letter topic (".DLT") with the same partition count, because the
     * recoverer publishes a failed record to the same partition number.
     */
    @Bean
    public KafkaAdmin.NewTopics applicationTopics(KafkaTopicsProperties props) {
        KafkaTopicsProperties.Topics t = props.topics();
        return new KafkaAdmin.NewTopics(
                topic(t.paymentEvents(), props),
                dlt(t.paymentEvents(), props),
                topic(t.transferEvents(), props),
                dlt(t.transferEvents(), props),
                topic(t.webhookEvents(), props),
                dlt(t.webhookEvents(), props));
    }

    /**
     * Retries a failing record with exponential backoff, then parks it on "<topic>.DLT" so one
     * poison message cannot block the partition. Errors that retrying cannot fix go straight
     * to the DLT. Spring Boot applies this handler to every @KafkaListener automatically.
     */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate);

        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(4);
        backOff.setInitialInterval(1_000L);
        backOff.setMultiplier(2.0);
        backOff.setMaxInterval(10_000L);

        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff);
        handler.addNotRetryableExceptions(JsonProcessingException.class, IllegalArgumentException.class);
        return handler;
    }

    private static NewTopic topic(String name, KafkaTopicsProperties props) {
        return TopicBuilder.name(name)
                .partitions(props.partitions())
                .replicas(props.replicas())
                .build();
    }

    private static NewTopic dlt(String sourceTopic, KafkaTopicsProperties props) {
        return TopicBuilder.name(sourceTopic + ".DLT")
                .partitions(props.partitions())
                .replicas(props.replicas())
                .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(Duration.ofDays(14).toMillis()))
                .build();
    }
}