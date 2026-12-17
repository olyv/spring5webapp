package com.example.kafka;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Published by {@link PaymentService} to the {@code payments} topic after an
 * {@link OrderPlacedEvent} has been "paid".
 *
 * <p>{@code sourceEventId} links back to the order event that caused this
 * payment, which makes duplicate payments visible in the logs when an order
 * event is redelivered and processed twice.
 */
public record PaymentProcessedEvent(
        UUID eventId,
        UUID sourceEventId,
        String orderId,
        String customerId,
        BigDecimal amount,
        Instant occurredAt) {
}
