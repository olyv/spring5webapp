package com.example.slice;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@EnableJpaRepositories(basePackageClasses = OrderRepository.class)
@EntityScan(basePackageClasses = Order.class)
class OrderRepositorySliceTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private OrderRepository orderRepository;

    @AfterEach
    void tearDown() {
        entityManager.clear();
    }

    @Test
    void findByCustomerEmailAndStatusReturnsOnlyMatchingOrders() {
        //given
        Order order_1 = new Order("alice@example.com", BigDecimal.ONE, "PAID");
        Order order_2 = new Order("bob@example.com", BigDecimal.ONE, "PAID");
        Order order_3 = new Order("alice@example.com", BigDecimal.ONE, "NEW");

        List.of(order_1, order_2, order_3)
                .forEach(order -> entityManager.persistAndFlush(order));

        //when
        List<Order> foundOrders = orderRepository.findByCustomerEmailAndStatus("alice@example.com", "PAID");

        //then
        assertEquals(1, foundOrders.size());
        assertEquals("alice@example.com", foundOrders.getFirst().getCustomerEmail());
        assertEquals("PAID", foundOrders.getFirst().getStatus());
    }
}
