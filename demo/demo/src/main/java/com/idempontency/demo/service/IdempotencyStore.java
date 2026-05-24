package com.idempontency.demo.service;

import com.idempontency.demo.model.IdempotencyRecord;
import com.idempontency.demo.model.PaymentRequest;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe in-memory store for idempotency records.
 *
 * Each key gets its own ReentrantLock + Condition so that:
 * - Concurrent requests with the SAME key are serialized (one processes, others wait).
 * - Concurrent requests with DIFFERENT keys never block each other.
 */
@Component
public class IdempotencyStore {

    private final ConcurrentHashMap<String, IdempotencyRecord> store = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Condition> conditions = new ConcurrentHashMap<>();

    /** Returns (or creates) the lock for a given key. */
    public ReentrantLock getLockForKey(String key) {
        return locks.computeIfAbsent(key, k -> new ReentrantLock());
    }

    /** Returns (or creates) the condition variable tied to a key's lock. */
    public Condition getConditionForKey(String key) {
        ReentrantLock lock = getLockForKey(key);
        return conditions.computeIfAbsent(key, k -> lock.newCondition());
    }

    public boolean contains(String key) {
        return store.containsKey(key);
    }

    public IdempotencyRecord get(String key) {
        return store.get(key);
    }

    /** Saves a new PROCESSING record for the given key. */
    public void save(String key, PaymentRequest request) {
        store.put(key, new IdempotencyRecord(request));
    }

    /** Overwrites the record (used to update status to DONE with cached response). */
    public void update(String key, IdempotencyRecord record) {
        store.put(key, record);
    }
}
