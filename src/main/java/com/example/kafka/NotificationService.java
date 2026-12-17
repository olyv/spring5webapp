package com.example.kafka;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * End of the pipeline: consumes {@code payments} and "sends" a notification
 * (a log line). Same manual-ack and naive in-memory dedupe as
 * {@link PaymentService}, so duplicate payments show up here as duplicate
 * notifications unless the event id was already seen by this JVM.
 */
@Service
@Profile("kafka")
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final KafkaLabProperties properties;
    private final FailureInjector failures;
    // TODO(kafka-lab, stage 2): same problem as PaymentService — this set
    // forgets everything on restart, so a redelivered payment re-notifies.
    // Persist notified event ids (or make the notification itself idempotent
    // downstream). See learning_plan.md, Phase 2.
    private final Set<UUID> notifiedEventIds = ConcurrentHashMap.newKeySet();

    public NotificationService(KafkaLabProperties properties, FailureInjector failures) {
        this.properties = properties;
        this.failures = failures;
    }

    @KafkaListener(topics = KafkaTopics.PAYMENTS, groupId = "notification-service")
    public void onPayment(ConsumerRecord<String, PaymentProcessedEvent> record, Acknowledgment ack) {
        PaymentProcessedEvent event = record.value();
        log.info("[notification] received payment for order {} event {} from {}-{}@{}",
                event.orderId(), event.eventId(), record.topic(), record.partition(), record.offset());

        if (notifiedEventIds.contains(event.eventId())) {
            log.warn("[notification] duplicate delivery of payment event {} for order {} — skipping, acking",
                    event.eventId(), event.orderId());
            ack.acknowledge();
            return;
        }

        failures.maybeDelay("notification", properties.notification());
        failures.maybeFail("notification", properties.notification(), event.orderId());

        log.info("[notification] >>> customer {} notified: order {} paid {}",
                event.customerId(), event.orderId(), event.amount());

        notifiedEventIds.add(event.eventId());
        failures.pauseBeforeAck("notification", properties.notification(), event.orderId());
        ack.acknowledge();
    }

    public int notifiedCount() {
        return notifiedEventIds.size();
    }
}
