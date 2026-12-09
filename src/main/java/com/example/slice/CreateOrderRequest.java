package com.example.slice;

import java.math.BigDecimal;

/**
 * Incoming JSON payload for {@code POST /orders}.
 */
public record CreateOrderRequest(String email, BigDecimal amount, String status) {
}
