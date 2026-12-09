package com.example.slice;

import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Service layer for querying and creating {@link Order} records.
 */
@Service
public class OrderService {

    private final OrderRepository orderRepository;

    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public List<Order> findOrders(String email, String status) {
        return orderRepository.findByCustomerEmailAndStatus(email, status);
    }

    public Order createOrder(CreateOrderRequest request) {
        String resolvedStatus = (request.status() == null || request.status().isBlank())
                ? "NEW"
                : request.status();
        Order order = new Order(request.email(), request.amount(), resolvedStatus);
        return orderRepository.save(order);
    }
}
