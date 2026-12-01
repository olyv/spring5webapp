package com.example.beans;

public class PayPalPaymentProcessor implements PaymentProcessor {

    @Override
    public String provider() {
        return "paypal";
    }
}
