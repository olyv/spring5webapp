package com.example.idempotency;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;

import java.math.BigDecimal;

import static com.example.idempotency.IdempotencyStore.State.COMPLETED;
import static com.example.idempotency.IdempotencyStore.State.IN_PROGRESS;
import static org.springframework.http.HttpStatus.*;

/**
 * Idempotent {@code POST /payments} endpoint backed by {@link IdempotencyStore}.
 */
@RestController
@RequestMapping("/payments")
public class PaymentController {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final IdempotencyStore idempotencyStore;
    private final PaymentService paymentService;

    public PaymentController(IdempotencyStore idempotencyStore, PaymentService paymentService) {
        this.idempotencyStore = idempotencyStore;
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<?> createPayment(
            @RequestHeader(value = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            @RequestBody(required = false) PaymentRequest request) throws HttpClientErrorException {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return new ResponseEntity<>(BAD_REQUEST);
        }
        if (request == null || request.amount().compareTo(BigDecimal.ZERO) <= 0 || request.currency().isBlank()) {
            return new ResponseEntity<>(BAD_REQUEST);
        }
        IdempotencyStore.Entry key = idempotencyStore.acquireOrGet(idempotencyKey);
        if (key != null && key.state().equals(IN_PROGRESS)) {
            return new ResponseEntity<>(CONFLICT);
        }
        if (key != null && key.state().equals(COMPLETED)) {
            return new ResponseEntity<>(key.body(), key.status());
        }
        try {
            PaymentReceipt receipt = paymentService.charge(request);
            idempotencyStore.markCompleted(idempotencyKey, CREATED, receipt);
            return new ResponseEntity<>(receipt, CREATED);
        } catch (RuntimeException e) {
            idempotencyStore.release(idempotencyKey);
            throw e;
        }
    }
}
