
package com.benudhar.securetransfer.kafka.config;

import com.benudhar.securetransfer.kafka.topic.KafkaTopicsProperties;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

import java.time.Duration;

@Configuration
@EnableConfigurationProperties(KafkaTopicsProperties.class)
public class KafkaTopicConfig {

    private static final String DLT_SUFFIX = ".DLT";
    private static final Duration DLT_RETENTION = Duration.ofDays(14);

    /**
     * Declares business topics and their corresponding dead-letter topics.
     */
    @Bean
    public KafkaAdmin.NewTopics applicationTopics(KafkaTopicsProperties properties) {

        return new KafkaAdmin.NewTopics(
                // Payment topics
                topic(
                        properties.topics().paymentEvents(),
                        properties.topicSettings().payment().partitions(),
                        properties.replicas()
                ),
                dlt(
                        properties.topics().paymentEvents(),
                        properties.topicSettings().payment().partitions(),
                        properties.replicas()
                ),

                // Transfer topics
                topic(
                        properties.topics().transferEvents(),
                        properties.topicSettings().transfer().partitions(),
                        properties.replicas()
                ),
                dlt(
                        properties.topics().transferEvents(),
                        properties.topicSettings().transfer().partitions(),
                        properties.replicas()
                ),

                // Webhook topics
                topic(
                        properties.topics().webhookEvents(),
                        properties.topicSettings().webhook().partitions(),
                        properties.replicas()
                ),
                dlt(
                        properties.topics().webhookEvents(),
                        properties.topicSettings().webhook().partitions(),
                        properties.replicas()
                )
        );
    }

    private NewTopic topic(
            String name,
            int partitions,
            short replicas) {

        return TopicBuilder.name(name)
                .partitions(partitions)
                .replicas(replicas)
                .build();
    }

    private NewTopic dlt(
            String sourceTopic,
            int partitions,
            short replicas) {

        return TopicBuilder.name(sourceTopic + DLT_SUFFIX)
                .partitions(partitions)
                .replicas(replicas)
                .config(
                        TopicConfig.RETENTION_MS_CONFIG,
                        String.valueOf(DLT_RETENTION.toMillis())
                )
                .build();
    }
}
