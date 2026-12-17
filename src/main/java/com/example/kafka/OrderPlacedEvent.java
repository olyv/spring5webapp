package com.example.kafka;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Published by {@link OrderService} to the {@code orders} topic.
 *
 * <p>{@code eventId} identifies this delivery attempt's business event and is
 * what consumers use for idempotency checks. {@code orderId} identifies the
 * order itself and is the default Kafka message key, so all events for one
 * order land in the same partition and keep their relative order there.
 */
// TODO(kafka-lab, stretch): schema evolution. Add a field to this event
// while old messages are still in the topic and an old consumer is running.
// What breaks, what is silently ignored, and would a schema registry
// (Avro/JSON Schema with compatibility checks) have caught it?
// See learning_plan.md, Phase 7.
public record OrderPlacedEvent(
        UUID eventId,
        String orderId,
        String customerId,
        BigDecimal amount,
        Instant occurredAt) {
}
