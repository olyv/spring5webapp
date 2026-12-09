package com.example.slice;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * REST controller exposing {@code GET /orders} and {@code POST /orders}.
 */
@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public ResponseEntity<?> getOrders(
            @RequestParam(required = false) String email,
            @RequestParam(defaultValue = "NEW") String status) {
        if (email == null || email.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Query parameter 'email' must not be blank"));
        }
        return ResponseEntity.ok(orderService.findOrders(email, status));
    }

    @PostMapping
    public ResponseEntity<?> createOrder(@RequestBody(required = false) CreateOrderRequest request) {
        if (request == null || request.email() == null || request.email().isBlank()
                || request.amount() == null || request.amount().signum() <= 0) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Request body must include non-blank email and positive amount"));
        }
        Order created = orderService.createOrder(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
}
