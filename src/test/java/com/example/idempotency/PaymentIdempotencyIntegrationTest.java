package com.example.idempotency;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentIdempotencyIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    PaymentService paymentService;

    @Autowired
    IdempotencyStore idempotencyStore;

    @BeforeEach
    void resetState() {
        idempotencyStore.clear();
        paymentService.resetChargeCount();
    }

    @Test
    void sequentialRequestsWithSameKeyReturnIdenticalReceiptAndChargeOnce() throws Exception {
        String payload = """
                {
                  "amount": 49.99,
                  "currency": "USD"
                }
                """;

        MvcResult first = mockMvc.perform(post("/payments")
                        .header(PaymentController.IDEMPOTENCY_KEY_HEADER, "order-1001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(49.99))
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.status").value("CHARGED"))
                .andExpect(jsonPath("$.paymentId").isNotEmpty())
                .andReturn();

        MvcResult second = mockMvc.perform(post("/payments")
                        .header(PaymentController.IDEMPOTENCY_KEY_HEADER, "order-1001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();

        assertEquals(first.getResponse().getContentAsString(), second.getResponse().getContentAsString());
        assertEquals(1, paymentService.getChargeCount());
    }

    @Test
    void requestWithNewIdempotencyKeyExecutesSecondCharge() throws Exception {
        String firstPayload = """
                {
                  "amount": 25.00,
                  "currency": "EUR"
                }
                """;
        String secondPayload = """
                {
                  "amount": 75.50,
                  "currency": "EUR"
                }
                """;

        MvcResult first = mockMvc.perform(post("/payments")
                        .header(PaymentController.IDEMPOTENCY_KEY_HEADER, "key-alpha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstPayload))
                .andExpect(status().isCreated())
                .andReturn();

        MvcResult second = mockMvc.perform(post("/payments")
                        .header(PaymentController.IDEMPOTENCY_KEY_HEADER, "key-beta")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(75.50))
                .andReturn();

        assertEquals(2, paymentService.getChargeCount());
        assertNotEquals(first.getResponse().getContentAsString(), second.getResponse().getContentAsString());
    }

    @Test
    void missingOrBlankIdempotencyKeyReturnsBadRequestWithoutCharging() throws Exception {
        String payload = """
                {
                  "amount": 10.00,
                  "currency": "USD"
                }
                """;

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/payments")
                        .header(PaymentController.IDEMPOTENCY_KEY_HEADER, "   ")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest());

        assertEquals(0, paymentService.getChargeCount());
    }

    @Test
    void inProgressKeyReturnsConflictViaMockMvc() throws Exception {
        idempotencyStore.acquireOrGet("in-flight-key");

        mockMvc.perform(post("/payments")
                        .header(PaymentController.IDEMPOTENCY_KEY_HEADER, "in-flight-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 19.99,
                                  "currency": "GBP"
                                }
                                """))
                .andExpect(status().isConflict());

        assertEquals(0, paymentService.getChargeCount());
    }

    @Test
    void concurrentDuplicateMidFlightReturnsConflictAndChargesOnlyOnce() throws Exception {
        CountDownLatch enteredCharge = new CountDownLatch(1);
        CountDownLatch releaseCharge = new CountDownLatch(1);

        PaymentService blockingService = new PaymentService() {
            @Override
            public PaymentReceipt charge(PaymentRequest request) {
                enteredCharge.countDown();
                try {
                    assertTrue(releaseCharge.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                return super.charge(request);
            }
        };

        PaymentController controller = new PaymentController(new IdempotencyStore(), blockingService);
        PaymentRequest request = new PaymentRequest(new BigDecimal("120.00"), "USD");

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<ResponseEntity<?>> firstFuture = pool.submit(
                    () -> controller.createPayment("concurrent-key", request));

            assertTrue(enteredCharge.await(5, TimeUnit.SECONDS));

            ResponseEntity<?> duplicateResponse = controller.createPayment("concurrent-key", request);
            assertEquals(HttpStatus.CONFLICT, duplicateResponse.getStatusCode());

            releaseCharge.countDown();

            ResponseEntity<?> firstResponse = firstFuture.get(5, TimeUnit.SECONDS);
            assertEquals(HttpStatus.CREATED, firstResponse.getStatusCode());
            assertEquals(1, blockingService.getChargeCount());

            ResponseEntity<?> replayResponse = controller.createPayment("concurrent-key", request);
            assertEquals(List.of(HttpStatus.CREATED, firstResponse.getBody()),
                    List.of(replayResponse.getStatusCode(), replayResponse.getBody()));
            assertEquals(1, blockingService.getChargeCount());
        }
    }
}
