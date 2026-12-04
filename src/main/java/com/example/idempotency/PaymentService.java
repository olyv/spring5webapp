package com.example.idempotency;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Executes payment charges and tracks actual executions with an {@link AtomicInteger}.
 */
@Service
public class PaymentService {

    private final AtomicInteger chargeCount = new AtomicInteger(0);

    public PaymentReceipt charge(PaymentRequest request) {
        chargeCount.incrementAndGet();
        return new PaymentReceipt(
                UUID.randomUUID().toString(),
                request.amount(),
                request.currency(),
                "CHARGED",
                Instant.now());
    }

    public int getChargeCount() {
        return chargeCount.get();
    }

    public void resetChargeCount() {
        chargeCount.set(0);
    }
}
