package com.example.kafka;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * HTTP handles for driving experiments:
 *
 * <pre>
 * curl -X POST localhost:8080/kafka/orders -H 'Content-Type: application/json' \
 *      -d '{"customerId":"cust-1","amount":42.50}'
 * curl -X POST 'localhost:8080/kafka/orders/batch?count=100&amp;customerId=cust-1'
 * curl localhost:8080/kafka/lab/status
 * </pre>
 */
@RestController
@Profile("kafka")
@RequestMapping("/kafka")
public class OrderController {

    private final OrderService orderService;
    private final PaymentService paymentService;
    private final NotificationService notificationService;

    public OrderController(OrderService orderService,
                           PaymentService paymentService,
                           NotificationService notificationService) {
        this.orderService = orderService;
        this.paymentService = paymentService;
        this.notificationService = notificationService;
    }

    public record CreateOrderRequest(String orderId, String customerId, BigDecimal amount) {
    }

    @PostMapping("/orders")
    public ResponseEntity<OrderService.PublishOutcome> placeOrder(@RequestBody CreateOrderRequest request) {
        String customerId = request.customerId() == null ? "cust-1" : request.customerId();
        BigDecimal amount = request.amount() == null ? BigDecimal.TEN : request.amount();
        OrderService.PublishOutcome outcome = (request.orderId() == null || request.orderId().isBlank())
                ? orderService.placeOrder(customerId, amount)
                : orderService.placeOrder(request.orderId(), customerId, amount);
        HttpStatus status = switch (outcome.status()) {
            case PUBLISHED -> HttpStatus.CREATED;
            // Not a failure and not a success: the caller must not assume either.
            case UNKNOWN -> HttpStatus.ACCEPTED;
            case FAILED -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        return ResponseEntity.status(status).body(outcome);
    }

    /** Floods the orders topic — for lag, partition assignment and ordering experiments. */
    @PostMapping("/orders/batch")
    public Map<String, Object> placeBatch(@RequestParam(defaultValue = "100") int count,
                                          @RequestParam(defaultValue = "cust-1") String customerId) {
        List<OrderService.PublishOutcome> outcomes = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            outcomes.add(orderService.placeOrder(customerId, BigDecimal.valueOf(i + 1L)));
        }
        long published = outcomes.stream()
                .filter(o -> o.status() == OrderService.PublishOutcome.Status.PUBLISHED)
                .count();
        return Map.of("requested", count, "published", published, "outcomes", outcomes);
    }

    // TODO(kafka-lab, stage 5): this in-memory counter is not observability.
    // Expose real signals instead: consumer lag per partition/group,
    // rebalance events, DLT depth, publish latency/outcome counts
    // (Micrometer + Actuator), with an alert threshold you can justify.
    // See learning_plan.md, Phase 5.
    @GetMapping("/lab/status")
    public Map<String, Integer> status() {
        return Map.of(
                "paymentsProcessedByThisInstance", paymentService.processedCount(),
                "notificationsSentByThisInstance", notificationService.notifiedCount());
    }
}
