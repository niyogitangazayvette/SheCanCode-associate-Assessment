# Idempotency Gateway — IgirePay Technologies

A Spring Boot API that ensures payment requests are processed **exactly once**, no matter how many times a client retries.

---

## Architecture Diagram

```
Client                        Idempotency Gateway
  |                                   |
  |-- POST /process-payment --------> |
  |   Header: Idempotency-Key: abc    |
  |   Body:   { amount, currency }    |
  |                                   |
  |                          Is key known?
  |                         /         \
  |                       NO          YES
  |                       |            |
  |               Save key as          Same body?
  |               PROCESSING          /         \
  |                       |         NO           YES
  |               Process payment    |             |
  |               (2s delay)      Return 409    Still processing?
  |                       |       Conflict      /           \
  |               Save result as             YES             NO
  |               DONE + cache it            |               |
  |                       |              Wait for         Return cached
  |                       |              result           response +
  |<-- 201 Created -------+              then             X-Cache-Hit: true
  |                                   return it
```

---

## Setup Instructions

### Requirements
- Java 17 or 21
- Maven (bundled with IntelliJ or install separately)

### Run the project

```bash
cd demo
./mvnw spring-boot:run
```

Or open in IntelliJ and click ▶️ Run on `DemoApplication.java`.

The server starts at: `http://localhost:8080`

---

## API Documentation

### POST `/process-payment`

Processes a payment. Idempotent — safe to retry.

**Required Header:**
```
Idempotency-Key: <unique-string>
```

**Request Body:**
```json
{
  "amount": 100,
  "currency": "RWF"
}
```

---

### Scenario 1 — First request (Happy Path)

```
POST /process-payment
Idempotency-Key: key-001
{ "amount": 100, "currency": "RWF" }
```

Response `201 Created`:
```json
{
  "status": "success",
  "message": "Charged 100 RWF",
  "transactionId": "a3f9..."
}
```

---

### Scenario 2 — Duplicate request (same key, same body)

```
POST /process-payment
Idempotency-Key: key-001
{ "amount": 100, "currency": "RWF" }
```

Response `201 Created` (instant, no 2s delay):
```
Header: X-Cache-Hit: true
```
```json
{
  "status": "success",
  "message": "Charged 100 RWF",
  "transactionId": "a3f9..."   ← same transaction ID as before
}
```

---

### Scenario 3 — Same key, different body (fraud/error check)

```
POST /process-payment
Idempotency-Key: key-001
{ "amount": 500, "currency": "RWF" }
```

Response `409 Conflict`:
```json
{
  "error": "Conflict",
  "message": "Idempotency key already used for a different request body."
}
```

---

### Scenario 4 — Missing header

```
POST /process-payment
(no Idempotency-Key header)
```

Response `400 Bad Request`:
```json
{
  "error": "Bad Request",
  "message": "Missing required header: Idempotency-Key"
}
```

---

## Design Decisions

### In-memory store (ConcurrentHashMap)
Chosen for simplicity. In production you'd use Redis with TTL support so keys expire across server restarts and multiple instances.

### Per-key locking (ReentrantLock + Condition)
Each idempotency key gets its own lock. This means:
- Two requests with the **same key** are serialized — one processes, the other waits.
- Two requests with **different keys** never block each other.

This is more efficient than a single global lock.

### Race condition handling (Bonus)
If Request A and Request B arrive at the same time with the same key:
1. Request A acquires the lock, saves status = `PROCESSING`, releases lock, starts the 2s payment.
2. Request B acquires the lock, sees status = `PROCESSING`, calls `condition.await()` (releases lock and sleeps).
3. Request A finishes, re-acquires lock, saves status = `DONE`, calls `condition.signalAll()`.
4. Request B wakes up, reads the cached result, returns it with `X-Cache-Hit: true`.

No double charge. No 409 error. Exactly as required.

---

## Developer's Choice — Input Validation

**What I added:** The API rejects requests where `amount <= 0` or `currency` is missing/blank, returning a `400 Bad Request` before any idempotency logic runs.

**Why this matters for a real Fintech company:**
- A payment of `0` or a negative amount should never reach the processing layer.
- Without this, a buggy client could store a bad request under an idempotency key, and every retry of that key would replay the bad cached response forever.
- Validating early keeps the idempotency store clean and prevents garbage data from being cached.

In a production system you'd extend this with currency whitelist validation, amount range limits, and authentication checks.
