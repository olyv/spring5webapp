package com.example.kafka;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderServiceTest {

    private final KafkaTemplate<String, Object> kafkaTemplate = mock(KafkaTemplate.class);

    private OrderService orderService(KafkaLabProperties.OrderKey orderKey, Duration publishTimeout) {
        KafkaLabProperties properties = new KafkaLabProperties(
                3, 3, orderKey, publishTimeout,
                KafkaLabProperties.Consumer.defaults(), KafkaLabProperties.Consumer.defaults());
        return new OrderService(kafkaTemplate, properties);
    }

    private void stubSuccessfulPublish() {
        RecordMetadata metadata = new RecordMetadata(
                new TopicPartition(KafkaTopics.ORDERS, 1), 7L, 0, System.currentTimeMillis(), 0, 0);
        SendResult<String, Object> result = new SendResult<>(
                new ProducerRecord<>(KafkaTopics.ORDERS, "key", new Object()), metadata);
        when(kafkaTemplate.send(eq(KafkaTopics.ORDERS), any(), any()))
                .thenReturn(CompletableFuture.completedFuture(result));
    }

    @Test
    void keyIsOrderIdByDefault() {
        stubSuccessfulPublish();

        OrderService.PublishOutcome outcome = orderService(
                KafkaLabProperties.OrderKey.ORDER_ID, Duration.ofSeconds(5))
                .placeOrder("order-42", "cust-1", BigDecimal.TEN);

        assertEquals(OrderService.PublishOutcome.Status.PUBLISHED, outcome.status());
        assertEquals("order-42", outcome.key());
        assertEquals(1, outcome.partition());
        assertEquals(7L, outcome.offset());
    }

    @Test
    void keyCanBeCustomerIdForOrderingExperiments() {
        stubSuccessfulPublish();

        OrderService.PublishOutcome outcome = orderService(
                KafkaLabProperties.OrderKey.CUSTOMER_ID, Duration.ofSeconds(5))
                .placeOrder("order-42", "cust-1", BigDecimal.TEN);

        assertEquals("cust-1", outcome.key());
        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        verify(kafkaTemplate).send(eq(KafkaTopics.ORDERS), keyCaptor.capture(), any());
        assertEquals("cust-1", keyCaptor.getValue());
    }

    @Test
    void publishTimeoutIsUnknownNotFailed() {
        // A future that never completes: broker may or may not have the record.
        when(kafkaTemplate.send(eq(KafkaTopics.ORDERS), any(), any()))
                .thenReturn(new CompletableFuture<>());

        OrderService.PublishOutcome outcome = orderService(
                KafkaLabProperties.OrderKey.ORDER_ID, Duration.ofMillis(50))
                .placeOrder("order-42", "cust-1", BigDecimal.TEN);

        assertEquals(OrderService.PublishOutcome.Status.UNKNOWN, outcome.status());
    }
}
