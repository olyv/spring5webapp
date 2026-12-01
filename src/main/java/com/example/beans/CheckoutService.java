package com.example.beans;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * 🧩 Demonstrates @Primary vs @Qualifier at injection points:
 * - defaultProcessor has no @Qualifier, so Spring injects the @Primary bean (CardPaymentProcessor).
 * - payPalProcessor uses @Qualifier("payPalPaymentProcessor") to override @Primary.
 */
@Service
public class CheckoutService {

    final PaymentProcessor defaultProcessor;
    final PaymentProcessor payPalProcessor;

    public CheckoutService(
            PaymentProcessor defaultProcessor,
            @Qualifier("payPalPaymentProcessor") PaymentProcessor payPalProcessor) {
        this.defaultProcessor = defaultProcessor;
        this.payPalProcessor = payPalProcessor;
    }
}
