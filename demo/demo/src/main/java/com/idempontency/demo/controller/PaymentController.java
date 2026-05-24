package com.idempontency.demo.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.idempontency.demo.model.IdempotencyRecord;
import com.idempontency.demo.model.PaymentRequest;
import com.idempontency.demo.service.IdempotencyStore;
import com.idempontency.demo.service.PaymentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

@RestController
@RequestMapping("/process-payment")
public class PaymentController {

    private final IdempotencyStore idempotencyStore;
    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;

    public PaymentController(IdempotencyStore idempotencyStore,
                             PaymentService paymentService,
                             ObjectMapper objectMapper) {
        this.idempotencyStore = idempotencyStore;
        this.paymentService = paymentService;
        this.objectMapper = objectMapper;
    }

    @PostMapping
    public ResponseEntity<Object> processPayment(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody PaymentRequest request) {

        // --- Validate the request body ---
        if (request.getAmount() <= 0 || request.getCurrency() == null || request.getCurrency().isBlank()) {
            return ResponseEntity.badRequest().body(
                Map.of("error", "Bad Request", "message", "amount must be > 0 and currency is required")
            );
        }

        ReentrantLock lock = idempotencyStore.getLockForKey(idempotencyKey);
        Condition done = idempotencyStore.getConditionForKey(idempotencyKey);

        lock.lock();
        try {
            // --- Check if we've seen this key before ---
            if (idempotencyStore.contains(idempotencyKey)) {
                IdempotencyRecord record = idempotencyStore.get(idempotencyKey);

                // User Story 3: Same key, different body → reject immediately
                if (!record.getOriginalRequest().equals(request)) {
                    return ResponseEntity.status(HttpStatus.CONFLICT).body(
                        Map.of(
                            "error", "Conflict",
                            "message", "Idempotency key already used for a different request body."
                        )
                    );
                }

                // BONUS — Race condition: Request A is still processing, Request B waits
                while (record.getStatus() == IdempotencyRecord.Status.PROCESSING) {
                    done.await(); // releases lock and waits until signalled
                    record = idempotencyStore.get(idempotencyKey); // re-read after waking up
                }

                // User Story 2: Replay the cached response
                return buildCachedResponse(record);
            }

            // --- First time: register as PROCESSING so concurrent duplicates wait ---
            idempotencyStore.save(idempotencyKey, request);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Interrupted", "message", "Request was interrupted."));
        } finally {
            lock.unlock();
        }

        // --- Process the payment OUTSIDE the lock (other keys are not blocked) ---
        String responseBody = paymentService.process(request);

        // --- Save result and wake up any waiting duplicates ---
        lock.lock();
        try {
            IdempotencyRecord record = idempotencyStore.get(idempotencyKey);
            record.setCachedResponse(responseBody);
            record.setCachedStatusCode(HttpStatus.CREATED.value());
            record.setStatus(IdempotencyRecord.Status.DONE);
            idempotencyStore.update(idempotencyKey, record);
            done.signalAll(); // wake up any Request B's that were waiting
        } finally {
            lock.unlock();
        }

        // --- Return the fresh 201 response ---
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(objectMapper.readValue(responseBody, Object.class));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Internal error", "message", e.getMessage()));
        }
    }

    // Builds a replayed response from the cache
    private ResponseEntity<Object> buildCachedResponse(IdempotencyRecord record) {
        try {
            return ResponseEntity.status(record.getCachedStatusCode())
                    .header("X-Cache-Hit", "true")
                    .body(objectMapper.readValue(record.getCachedResponse(), Object.class));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Replay error", "message", e.getMessage()));
        }
    }
}
