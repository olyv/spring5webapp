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
public record OrderPlacedEvent(
        UUID eventId,
        String orderId,
        String customerId,
        BigDecimal amount,
        Instant occurredAt) {
}
