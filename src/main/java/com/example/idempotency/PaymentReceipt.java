package com.example.idempotency;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Receipt returned when a payment charge is processed or replayed from the idempotency store.
 */
public record PaymentReceipt(
        String paymentId,
        BigDecimal amount,
        String currency,
        String status,
        Instant processedAt) {
}
