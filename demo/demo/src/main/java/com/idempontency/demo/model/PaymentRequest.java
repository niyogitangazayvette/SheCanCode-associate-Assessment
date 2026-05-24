package com.idempontency.demo.model;

import java.util.Objects;

public class PaymentRequest {

    private double amount;
    private String currency;

    // Default constructor (needed for JSON parsing)
    public PaymentRequest() {}

    public PaymentRequest(double amount, String currency) {
        this.amount = amount;
        this.currency = currency;
    }

    public double getAmount() { return amount; }
    public void setAmount(double amount) { this.amount = amount; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    // Used to detect if the same key is being reused with a different body
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PaymentRequest that)) return false;
        return Double.compare(that.amount, amount) == 0
                && Objects.equals(currency, that.currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(amount, currency);
    }
}
