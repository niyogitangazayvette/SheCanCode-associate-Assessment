package com.idempontency.demo.service;

import com.idempontency.demo.model.PaymentRequest;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Simulates payment processing with a 2-second delay.
 */
@Service
public class PaymentService {

    public String process(PaymentRequest request) {
        try {
            // Simulate real payment processing time
            Thread.sleep(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        String transactionId = UUID.randomUUID().toString();
        return String.format(
            "{\"status\":\"success\",\"message\":\"Charged %.0f %s\",\"transactionId\":\"%s\"}",
            request.getAmount(),
            request.getCurrency(),
            transactionId
        );
    }
}
