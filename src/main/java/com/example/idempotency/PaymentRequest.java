package com.example.idempotency;

import java.math.BigDecimal;

/**
 * Incoming JSON payload for {@code POST /payments}.
 */
public record PaymentRequest(BigDecimal amount, String currency) {
}
