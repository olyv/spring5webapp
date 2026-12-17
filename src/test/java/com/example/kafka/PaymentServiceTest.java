package com.example.kafka;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.SendResult;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the offset/idempotency discipline — no broker needed.
 * The broker-level behaviour (redelivery, rebalancing, ISR) is what the
 * experiments in docs/kafka_experiments.md are for.
 */
// TODO(kafka-lab, stage 6): these are unit tests with a mocked template.
// Add integration tests (Testcontainers Kafka or EmbeddedKafka) that pin
// down broker-level behaviour: redelivery after a crash before ack, DLT
// routing for a poison message, duplicate delivery handling.
// See learning_plan.md, Phase 6.
class PaymentServiceTest {

    private final KafkaTemplate<String, Object> kafkaTemplate = mock(KafkaTemplate.class);
    private final Acknowledgment ack = mock(Acknowledgment.class);

    private PaymentService paymentService(KafkaLabProperties.Consumer consumerSettings) {
        KafkaLabProperties properties = new KafkaLabProperties(
                3, 3, KafkaLabProperties.OrderKey.ORDER_ID, Duration.ofSeconds(5),
                consumerSettings, KafkaLabProperties.Consumer.defaults());
        return new PaymentService(kafkaTemplate, properties, new FailureInjector());
    }

    private ConsumerRecord<String, OrderPlacedEvent> orderRecord(String orderId) {
        OrderPlacedEvent event = new OrderPlacedEvent(
                UUID.randomUUID(), orderId, "cust-1", BigDecimal.TEN, Instant.now());
        return new ConsumerRecord<>(KafkaTopics.ORDERS, 0, 0L, orderId, event);
    }

    private void stubSuccessfulPublish() {
        RecordMetadata metadata = new RecordMetadata(
                new TopicPartition(KafkaTopics.PAYMENTS, 0), 0L, 0, System.currentTimeMillis(), 0, 0);
        SendResult<String, Object> result = new SendResult<>(
                new ProducerRecord<>(KafkaTopics.PAYMENTS, "key", new Object()), metadata);
        when(kafkaTemplate.send(eq(KafkaTopics.PAYMENTS), any(), any()))
                .thenReturn(CompletableFuture.completedFuture(result));
    }

    @Test
    void publishesPaymentThenAcks() {
        stubSuccessfulPublish();
        PaymentService service = paymentService(KafkaLabProperties.Consumer.defaults());

        service.onOrder(orderRecord("order-1"), ack);

        verify(kafkaTemplate, times(1)).send(eq(KafkaTopics.PAYMENTS), eq("order-1"), any());
        verify(ack, times(1)).acknowledge();
        assertEquals(1, service.processedCount());
    }

    @Test
    void duplicateDeliveryIsAckedWithoutChargingAgain() {
        stubSuccessfulPublish();
        PaymentService service = paymentService(KafkaLabProperties.Consumer.defaults());
        ConsumerRecord<String, OrderPlacedEvent> record = orderRecord("order-1");

        service.onOrder(record, ack);
        service.onOrder(record, ack); // same eventId redelivered

        verify(kafkaTemplate, times(1)).send(eq(KafkaTopics.PAYMENTS), any(), any());
        verify(ack, times(2)).acknowledge();
    }

    @Test
    void injectedFailureThrowsAndDoesNotAck() {
        PaymentService service = paymentService(new KafkaLabProperties.Consumer(
                Duration.ZERO, "poison-", Duration.ZERO));

        assertThrows(IllegalStateException.class, () -> service.onOrder(orderRecord("poison-1"), ack));

        verify(kafkaTemplate, never()).send(any(), any(), any());
        verify(ack, never()).acknowledge();
    }
}
