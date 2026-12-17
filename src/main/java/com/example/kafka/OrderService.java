package com.example.kafka;

import org.apache.kafka.clients.producer.RecordMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Entry point of the pipeline: turns an order into an {@link OrderPlacedEvent}
 * on the {@code orders} topic.
 *
 * <p>The interesting part is the return value. A producer send is asynchronous;
 * "the future timed out" does <em>not</em> mean "the broker does not have the
 * message". {@link PublishOutcome.Status#UNKNOWN} makes that ambiguity explicit
 * instead of pretending the order either definitely happened or definitely did not.
 */
@Service
@Profile("kafka")
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final KafkaLabProperties properties;

    public OrderService(KafkaTemplate<String, Object> kafkaTemplate, KafkaLabProperties properties) {
        this.kafkaTemplate = kafkaTemplate;
        this.properties = properties;
    }

    // TODO(kafka-lab, stage 3): this publishes straight to Kafka with no
    // database write, so there is no dual-write problem *yet*. Once orders
    // are persisted, writing the order row and publishing the event are two
    // systems with no shared transaction — implement the transactional
    // outbox (order + outbox row in one DB transaction, relay publishes).
    // See learning_plan.md, Phase 3.
    public PublishOutcome placeOrder(String customerId, BigDecimal amount) {
        String orderId = "order-" + UUID.randomUUID();
        return publish(new OrderPlacedEvent(UUID.randomUUID(), orderId, customerId, amount, Instant.now()));
    }

    /** Publishes an event with a caller-chosen order id (useful for poison-message experiments). */
    public PublishOutcome placeOrder(String orderId, String customerId, BigDecimal amount) {
        return publish(new OrderPlacedEvent(UUID.randomUUID(), orderId, customerId, amount, Instant.now()));
    }

    private PublishOutcome publish(OrderPlacedEvent event) {
        String key = switch (properties.orderKey()) {
            case ORDER_ID -> event.orderId();
            case CUSTOMER_ID -> event.customerId();
        };
        CompletableFuture<SendResult<String, Object>> future =
                kafkaTemplate.send(KafkaTopics.ORDERS, key, event);
        try {
            RecordMetadata metadata = future
                    .get(properties.publishTimeout().toMillis(), TimeUnit.MILLISECONDS)
                    .getRecordMetadata();
            log.info("[order] published order {} key={} -> {}-{}@{}",
                    event.orderId(), key, metadata.topic(), metadata.partition(), metadata.offset());
            return PublishOutcome.published(event, key, metadata.partition(), metadata.offset());
        } catch (TimeoutException e) {
            // TODO(kafka-lab): decide what the caller should do with UNKNOWN.
            // Options to evaluate after experiment 2: reconcile by querying
            // downstream state, retry with the same eventId (safe only if
            // consumers dedupe durably), or surface it for manual handling.
            // The broker may still append this record. Retrying blindly here is
            // how duplicates are born; the idempotent producer only dedupes
            // retries within one producer session.
            log.warn("[order] publish of order {} timed out after {} — outcome unknown, message may still land",
                    event.orderId(), properties.publishTimeout());
            return PublishOutcome.unknown(event, key);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return PublishOutcome.unknown(event, key);
        } catch (ExecutionException e) {
            log.error("[order] publish of order {} failed", event.orderId(), e.getCause());
            return PublishOutcome.failed(event, key, String.valueOf(e.getCause()));
        }
    }

    public record PublishOutcome(
            Status status,
            String orderId,
            UUID eventId,
            String key,
            Integer partition,
            Long offset,
            String error) {

        public enum Status {
            /** Broker acknowledged the record (acks=all: leader + in-sync replicas). */
            PUBLISHED,
            /** No acknowledgement in time. The record may or may not exist. */
            UNKNOWN,
            /** Producer reported a definite failure. */
            FAILED
        }

        static PublishOutcome published(OrderPlacedEvent event, String key, int partition, long offset) {
            return new PublishOutcome(Status.PUBLISHED, event.orderId(), event.eventId(), key, partition, offset, null);
        }

        static PublishOutcome unknown(OrderPlacedEvent event, String key) {
            return new PublishOutcome(Status.UNKNOWN, event.orderId(), event.eventId(), key, null, null, null);
        }

        static PublishOutcome failed(OrderPlacedEvent event, String key, String error) {
            return new PublishOutcome(Status.FAILED, event.orderId(), event.eventId(), key, null, null, error);
        }
    }
}
