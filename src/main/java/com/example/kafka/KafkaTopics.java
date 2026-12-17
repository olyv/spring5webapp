package com.example.kafka;

/**
 * Topic names for the Kafka failure lab.
 *
 * <p>Dead-letter topics follow Spring Kafka's {@code <topic>.DLT} convention,
 * which is what {@code DeadLetterPublishingRecoverer} uses by default.
 */
public final class KafkaTopics {

    public static final String ORDERS = "orders";
    public static final String PAYMENTS = "payments";
    public static final String ORDERS_DLT = ORDERS + ".DLT";
    public static final String PAYMENTS_DLT = PAYMENTS + ".DLT";

    private KafkaTopics() {
    }
}
