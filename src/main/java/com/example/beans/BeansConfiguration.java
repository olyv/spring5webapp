package com.example.beans;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * 🧩 Demonstrates @Bean + @Primary inside a @Configuration class:
 * Registers two PaymentProcessor beans of the same type and marks one as @Primary
 * so unqualified injection points resolve deterministically.
 */
@Configuration
public class BeansConfiguration {

    /**
     * ✅ @Bean + @Primary:
     * Marks cardPaymentProcessor as the default PaymentProcessor bean when multiple
     * PaymentProcessor beans exist in the ApplicationContext.
     * Any unqualified injection point (or context.getBean(PaymentProcessor.class)) receives this bean
     * instead of failing with NoUniqueBeanDefinitionException.
     */
    @Bean
    @Primary
    public PaymentProcessor cardPaymentProcessor() {
        return new CardPaymentProcessor();
    }

    /**
     * 🔄 Secondary @Bean:
     * Not marked @Primary, so Spring does not pick it for unqualified PaymentProcessor injection.
     * Consumers can still select it explicitly via @Qualifier("payPalPaymentProcessor").
     */
    @Bean("payPalPaymentProcessor")
    public PaymentProcessor payPalPaymentProcessor() {
        return new PayPalPaymentProcessor();
    }
}
