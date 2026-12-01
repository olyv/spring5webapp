package com.example.beans;

public class CardPaymentProcessor implements PaymentProcessor {

    @Override
    public String provider() {
        return "card";
    }
}
