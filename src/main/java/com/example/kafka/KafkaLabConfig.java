package com.example.kafka;

import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Wiring for the lab. Everything Kafka-related lives behind the {@code kafka}
 * profile so the rest of this application (and its tests) keep running without
 * a broker: {@code ./mvnw spring-boot:run -Dspring-boot.run.profiles=kafka}.
 */
@Configuration
@Profile("kafka")
@EnableConfigurationProperties(KafkaLabProperties.class)
public class KafkaLabConfig {

    /**
     * Producer used by {@link OrderService} and {@link PaymentService}.
     * Serializer/acks/idempotence settings come from {@code spring.kafka.producer.*}
     * in {@code application-kafka.yml} — those values are experiment variables.
     */
    @Bean
    public KafkaTemplate<String, Object> kafkaLabTemplate(KafkaProperties kafkaProperties) {
        DefaultKafkaProducerFactory<String, Object> producerFactory =
                new DefaultKafkaProducerFactory<>(kafkaProperties.buildProducerProperties());
        return new KafkaTemplate<>(producerFactory);
    }

    /**
     * Topics are created explicitly (auto-create is off in docker-compose) so
     * partition count and replication factor are visible, deliberate choices:
     * 3 partitions allow up to 3 consumers per group to work in parallel, and
     * replication factor 3 with min.insync.replicas=2 survives one broker loss
     * without losing acknowledged writes.
     */
    @Bean
    public KafkaAdmin.NewTopics kafkaLabTopics(KafkaLabProperties properties) {
        int partitions = properties.topicPartitions();
        int replicas = properties.topicReplicationFactor();
        String minInsync = String.valueOf(Math.min(2, replicas));
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(KafkaTopics.ORDERS).partitions(partitions).replicas(replicas)
                        .config("min.insync.replicas", minInsync).build(),
                TopicBuilder.name(KafkaTopics.PAYMENTS).partitions(partitions).replicas(replicas)
                        .config("min.insync.replicas", minInsync).build(),
                TopicBuilder.name(KafkaTopics.ORDERS_DLT).partitions(partitions).replicas(replicas)
                        .config("min.insync.replicas", minInsync).build(),
                TopicBuilder.name(KafkaTopics.PAYMENTS_DLT).partitions(partitions).replicas(replicas)
                        .config("min.insync.replicas", minInsync).build());
    }

    /**
     * What happens when a listener throws: retry the same record 3 times with
     * 1s backoff (blocking that partition — watch the lag), then publish it to
     * {@code <topic>.DLT} and commit its offset so the partition can move on.
     * Vary the backoff/attempts to feel the trade-off between recovery time and
     * head-of-line blocking.
     */
    // TODO(kafka-lab, stage 4): after experiment 6, compare this blocking
    // retry (head-of-line blocking on the partition) with non-blocking retry
    // topics (@RetryableTopic) and measure lag/ordering in both. Also build
    // a DLT replay path: a way to inspect, fix and republish dead letters
    // instead of letting them accumulate. See learning_plan.md, Phase 4.
    @Bean
    public CommonErrorHandler kafkaLabErrorHandler(KafkaTemplate<String, Object> kafkaLabTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaLabTemplate);
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, new FixedBackOff(1_000L, 3L));
        errorHandler.setCommitRecovered(true);
        return errorHandler;
    }
}
