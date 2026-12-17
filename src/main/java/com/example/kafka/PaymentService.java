package com.example.kafka;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Consumes {@code orders}, "charges" the customer, publishes to {@code payments}.
 *
 * <p>Offset discipline (manual ack mode, auto-commit off): the offset is
 * committed only after the payment event is acknowledged by the broker. That
 * gives at-least-once delivery — a crash between publishing the payment and
 * committing the offset redelivers the order.
 *
 * <p>The in-memory {@code processedEventIds} set is deliberately naive: it
 * dedupes redeliveries only while this JVM stays alive. Restart the process
 * and the same event is charged again. Replacing this set with a database
 * table with a unique constraint on {@code event_id} is the stage-2 experiment
 * (see {@code docs/kafka_experiments.md}, scenario 9).
 */
@Service
@Profile("kafka")
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final KafkaLabProperties properties;
    private final FailureInjector failures;
    // TODO(kafka-lab, stage 2): replace this in-memory set with a
    // processed_events table (event_id PRIMARY KEY) written in the same DB
    // transaction as the payment row, acking only after commit. First run
    // experiment 1 and watch this set fail to survive a restart.
    // See learning_plan.md, Phase 2.
    private final Set<UUID> processedEventIds = ConcurrentHashMap.newKeySet();

    public PaymentService(KafkaTemplate<String, Object> kafkaTemplate,
                          KafkaLabProperties properties,
                          FailureInjector failures) {
        this.kafkaTemplate = kafkaTemplate;
        this.properties = properties;
        this.failures = failures;
    }

    @KafkaListener(topics = KafkaTopics.ORDERS, groupId = "payment-service")
    public void onOrder(ConsumerRecord<String, OrderPlacedEvent> record, Acknowledgment ack) {
        OrderPlacedEvent event = record.value();
        log.info("[payment] received order {} event {} from {}-{}@{}",
                event.orderId(), event.eventId(), record.topic(), record.partition(), record.offset());

        if (processedEventIds.contains(event.eventId())) {
            log.warn("[payment] duplicate delivery of event {} for order {} — skipping charge, acking",
                    event.eventId(), event.orderId());
            ack.acknowledge();
            return;
        }

        failures.maybeDelay("payment", properties.consumer());
        failures.maybeFail("payment", properties.consumer(), event.orderId());

        PaymentProcessedEvent payment = new PaymentProcessedEvent(
                UUID.randomUUID(), event.eventId(), event.orderId(),
                event.customerId(), event.amount(), Instant.now());
        publishPayment(payment);

        // Side effect is done. Anything that goes wrong from here to the ack
        // (crash, kill, rebalance) means this order will be delivered again.
        processedEventIds.add(event.eventId());
        failures.pauseBeforeAck("payment", properties.consumer(), event.orderId());
        ack.acknowledge();
        log.info("[payment] charged order {} amount {} and committed offset {}",
                event.orderId(), event.amount(), record.offset());
    }

    // TODO(kafka-lab, stretch): this consume-transform-produce hop is where
    // Kafka transactions / exactly-once semantics apply (transactional
    // producer + read_committed + offset committed in the same transaction).
    // Evaluate it against the stage-2 database approach: what does each
    // guarantee, and what does each cost? See learning_plan.md, Phase 7.
    private void publishPayment(PaymentProcessedEvent payment) {
        try {
            kafkaTemplate.send(KafkaTopics.PAYMENTS, payment.orderId(), payment)
                    .get(properties.publishTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted publishing payment for " + payment.orderId(), e);
        } catch (ExecutionException | TimeoutException e) {
            // Throwing hands the record to the error handler: bounded retries,
            // then the dead-letter topic. The offset is not committed by us.
            throw new IllegalStateException("could not publish payment for " + payment.orderId(), e);
        }
    }

    public int processedCount() {
        return processedEventIds.size();
    }
}
