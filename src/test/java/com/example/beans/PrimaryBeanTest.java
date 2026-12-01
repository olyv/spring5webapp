package com.example.beans;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoUniqueBeanDefinitionException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.*;

class PrimaryBeanTest {

    @Test
    void primaryResolvesAmbiguityAndQualifierStillOverridesIt() {
        new ApplicationContextRunner()
                .withUserConfiguration(BeansConfiguration.class, CheckoutService.class)
                .run(context -> {
                    assertInstanceOf(CardPaymentProcessor.class, context.getBean(PaymentProcessor.class));

                    CheckoutService checkout = context.getBean(CheckoutService.class);
                    assertEquals("card", checkout.defaultProcessor.provider());
                    assertEquals("paypal", checkout.payPalProcessor.provider());
                });
    }

    @Test
    void multipleBeansWithoutPrimaryFailWithNoUniqueBeanDefinitionException() {
        new ApplicationContextRunner()
                .withBean("first", PaymentProcessor.class, () -> (PaymentProcessor) () -> "first")
                .withBean("second", PaymentProcessor.class, () -> (PaymentProcessor) () -> "second")
                .run(context -> assertThrows(
                        NoUniqueBeanDefinitionException.class,
                        () -> context.getBean(PaymentProcessor.class)));
    }
}
