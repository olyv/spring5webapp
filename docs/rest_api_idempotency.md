# REST API Idempotency for `POST /payments`

The `com.example.idempotency` package demonstrates how to make a non-idempotent `POST /payments` endpoint safe against client retries and concurrent duplicate submissions in Spring Boot 3 (Java 21).

## 1. Core Concept: Why `POST` Needs Explicit Idempotency

In HTTP semantics, an operation is **idempotent** if executing it multiple times produces the same server-side effect as executing it once:

* `GET`, `HEAD`, `PUT`, and `DELETE` are designed to be idempotent.
* `POST` is **not** idempotent by default—each `POST /payments` normally creates a new charge.

In distributed systems, clients often do not know whether a request succeeded when a network timeout, dropped connection, or gateway retry occurs. When a client retries a timed-out `POST /payments`, the server can receive the same payment request two or more times—causing a **double charge** unless the server deduplicates requests.

### The `Idempotency-Key` Pattern

To make `POST /payments` safe to retry:

1. The client generates a unique `Idempotency-Key` (for example, a UUID or order-attempt token) per logical payment action and sends it in the `Idempotency-Key` HTTP header.
2. If the client retries that exact payment after a timeout, it reuses the **same** `Idempotency-Key`.
3. A brand-new payment action uses a **new** `Idempotency-Key`.
4. Requests missing the `Idempotency-Key` header (or sending a blank value) are rejected immediately with `400 Bad Request` in `PaymentController` because the server cannot safely deduplicate them.

## 2. Concurrency & the Two-State Store (`IN_PROGRESS` vs `COMPLETED`)

### Why "Check Cache, Execute, Then Save" Has a Race Condition

A naive implementation that checks `map.get(key)` before charging and calls `map.put(key, receipt)` afterward has a **check-then-act (TOCTOU) race condition**: two concurrent requests with the same `Idempotency-Key` can both see a cache miss, both execute `PaymentService.charge(...)`, and double-charge the customer.

### Atomic Key Claiming with `ConcurrentHashMap.putIfAbsent`

`IdempotencyStore` eliminates this race by storing an `Entry` with an explicit `State` (`IN_PROGRESS` or `COMPLETED`) inside a `ConcurrentHashMap<String, Entry>` and claiming keys atomically via `putIfAbsent`:

| State | Meaning | Stored Data | Response to Duplicate Caller |
| --- | --- | --- | --- |
| `IN_PROGRESS` | First request claimed the key and is actively executing `PaymentService.charge(...)` | `State.IN_PROGRESS` | `409 Conflict` immediately |
| `COMPLETED` | First request finished charging and saved the result | `State.COMPLETED`, `HttpStatusCode`, response body (`PaymentReceipt`) | Replays the exact saved HTTP status (`201 Created`) and `PaymentReceipt` without calling `PaymentService` |

Walking through the lifecycle in `PaymentController` and `IdempotencyStore`:

1. **Claim (`acquireOrGet`):** Calls `entries.putIfAbsent(key, Entry.inProgress())`. Because `putIfAbsent` is atomic in `ConcurrentHashMap`, at most one thread receives `null` and owns execution for `key`.
2. **Concurrent duplicate (`IN_PROGRESS`):** Any second request arriving mid-flight receives the existing `IN_PROGRESS` entry and returns `409 Conflict` rather than blocking or executing a second charge.
3. **Completion (`markCompleted`):** Once `PaymentService.charge(request)` returns a `PaymentReceipt` (with a generated `paymentId` and `processedAt`), `IdempotencyStore` stores `Entry.completed(HttpStatus.CREATED, receipt)`. Subsequent retries immediately receive that identical receipt and status.
4. **Failure cleanup (`release`):** If an unexpected `RuntimeException` happens during charging, `entries.remove(key, Entry.inProgress())` removes the entry **only if it is still `IN_PROGRESS`**—preventing a failed attempt from leaving the key permanently locked in `IN_PROGRESS`, while never removing a `COMPLETED` entry.

## 3. Components in `com.example.idempotency`

* **`PaymentController`:** Exposes `POST /payments`. Validates `Idempotency-Key` (`400 Bad Request` if missing/blank) and the JSON `PaymentRequest` (`amount > 0`, non-blank `currency`), coordinates with `IdempotencyStore`, and delegates charging to `PaymentService`.
* **`IdempotencyStore`:** Thread-safe `ConcurrentHashMap`-backed store managing `IN_PROGRESS` and `COMPLETED` transitions.
* **`PaymentService`:** Simulates payment execution and increments an `AtomicInteger` (`chargeCount`) on every actual charge so tests can assert exact execution counts across threads.
* **`PaymentRequest` & `PaymentReceipt`:** Immutable Java 21 `record` DTOs for JSON serialization.

## 4. Production Considerations (Beyond This Minimal Demo)

This demo uses an in-memory `ConcurrentHashMap` to keep the focus on the concurrency mechanics. In a multi-instance production service, you would typically extend the same pattern with:

* **Shared persistent storage:** A database table (using a unique constraint on `idempotency_key` to replace `putIfAbsent`) or Redis (`SET key value NX EX <ttl>`) so keys survive restarts and are shared across replicas.
* **Key expiration (TTL):** Evicting old `COMPLETED` keys after a retention window (e.g., 24 hours) to bound memory/storage growth.
* **Request payload fingerprinting:** Storing a hash of the request body alongside the key and rejecting (`422` / `400`) if a client reuses an `Idempotency-Key` with a different `amount` or `currency`.

## 5. Verification (`PaymentIdempotencyIntegrationTest`)

`PaymentIdempotencyIntegrationTest` (`@SpringBootTest` + `@AutoConfigureMockMvc`) verifies all behaviors:

1. **Sequential replay:** Two `POST /payments` calls with the same `Idempotency-Key` return `201 Created` with the identical JSON body (`paymentId`, `processedAt`, etc.), while `paymentService.getChargeCount()` remains `1`.
2. **New key:** A request with a different `Idempotency-Key` executes a second charge (`chargeCount == 2`) and returns a distinct receipt.
3. **Validation:** Missing or whitespace-only `Idempotency-Key` headers return `400 Bad Request` with `0` charges.
4. **Mid-flight conflict:** A request arriving while a key is `IN_PROGRESS` (tested both via `MockMvc` and a real two-thread `CountDownLatch` test) returns `409 Conflict` without double-charging.
