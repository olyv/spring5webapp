package com.example.kafka;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Knobs for the failure experiments, bound from {@code kafka.lab.*}.
 *
 * <p>Defaults are the "everything works" baseline. Each experiment in
 * {@code docs/kafka_experiments.md} changes exactly one of these (or kills a
 * process/broker) so the observed effect has one candidate cause.
 */
@ConfigurationProperties(prefix = "kafka.lab")
public record KafkaLabProperties(
        int topicPartitions,
        int topicReplicationFactor,
        OrderKey orderKey,
        Duration publishTimeout,
        Consumer consumer,
        Consumer notification) {

    public KafkaLabProperties {
        if (topicPartitions <= 0) {
            topicPartitions = 3;
        }
        if (topicReplicationFactor <= 0) {
            topicReplicationFactor = 3;
        }
        if (orderKey == null) {
            orderKey = OrderKey.ORDER_ID;
        }
        if (publishTimeout == null) {
            publishTimeout = Duration.ofSeconds(15);
        }
        if (consumer == null) {
            consumer = Consumer.defaults();
        }
        if (notification == null) {
            notification = Consumer.defaults();
        }
    }

    /** Which field becomes the Kafka message key for order events. */
    public enum OrderKey {
        /** Ordering guaranteed per order, load spread across partitions. */
        ORDER_ID,
        /** Ordering guaranteed per customer, but a busy customer is a hot partition. */
        CUSTOMER_ID
    }

    /**
     * Failure-injection settings for one consumer.
     *
     * @param delay            artificial processing time per message (lag / slow consumer)
     * @param failForOrderPrefix orders whose id starts with this prefix always throw
     *                         (poison message / dead-letter experiments); empty disables it
     * @param pauseBeforeAck   sleep after the side effect but before the offset commit,
     *                         giving you a window to kill the process and watch redelivery
     */
    public record Consumer(Duration delay, String failForOrderPrefix, Duration pauseBeforeAck) {

        public Consumer {
            if (delay == null) {
                delay = Duration.ZERO;
            }
            if (failForOrderPrefix == null) {
                failForOrderPrefix = "";
            }
            if (pauseBeforeAck == null) {
                pauseBeforeAck = Duration.ZERO;
            }
        }

        static Consumer defaults() {
            return new Consumer(Duration.ZERO, "", Duration.ZERO);
        }
    }
}
