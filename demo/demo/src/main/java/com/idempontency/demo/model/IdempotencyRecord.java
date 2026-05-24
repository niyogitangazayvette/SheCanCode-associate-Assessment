package com.idempontency.demo.model;

/**
 * Stores everything we need to remember about a request we've seen before.
 */
public class IdempotencyRecord {

    public enum Status { PROCESSING, DONE }

    private final PaymentRequest originalRequest;
    private Status status;
    private String cachedResponse;   // the JSON string we'll replay
    private int cachedStatusCode;

    public IdempotencyRecord(PaymentRequest originalRequest) {
        this.originalRequest = originalRequest;
        this.status = Status.PROCESSING;
    }

    public PaymentRequest getOriginalRequest() { return originalRequest; }

    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }

    public String getCachedResponse() { return cachedResponse; }
    public void setCachedResponse(String cachedResponse) { this.cachedResponse = cachedResponse; }

    public int getCachedStatusCode() { return cachedStatusCode; }
    public void setCachedStatusCode(int cachedStatusCode) { this.cachedStatusCode = cachedStatusCode; }
}
