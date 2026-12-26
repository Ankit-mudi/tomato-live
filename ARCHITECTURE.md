# Architecture - Tomato Live

## Architecture Diagram
Client / Evaluator / Swagger (/docs)
        |
        v
Spring Boot 4.2.1 (Java 24)
  |-- RateLimitFilter (180 req/min)
  |-- JwtAuthFilter (RBAC)
  |-- Controllers (auth, orders, payments, dispatch, tracking, support, eval)
  |-- AsyncDispatchWorker (polling READY orders)
        |                          |
        v                          v
PostgreSQL 17.6            Upstash Redis (TLS)
(orders, events,           (rider GEO / TTL /
 locks, idempotency)        location cache)

## Data Model
- users: id, role (CUSTOMER, RESTAURANT, RIDER, ADMIN), credentials.
- orders: id, customer_id, restaurant_id, rider_id, status (PLACED, ACCEPTED, READY, PICKED_UP, DELIVERED, CANCELLED), total.
- order_events: id, order_id, event_type, payload, created_at (append-only audit log).
- idempotency_keys: idempotency key + scope + response snapshot to prevent duplicate orders.
- payment_events: event_id, order_id, status, processed_at (replay/dedup guard).
- riders: rider_id, capacity, availability status, last_seen_at.
- dispatch_offers: id, order_id, rider_id, status (PENDING, ACCEPTED, EXPIRED, REJECTED), expires_at.

## Key Flows
1. Order creation & idempotency: POST /api/orders with Idempotency-Key; strict state machine transitions.
2. Payment webhooks: POST /api/payments/webhook verifies HMAC-SHA256 X-Signature: t=<unix>,v1=<hex> over <t>.<raw_body> with secret whsec_aiopen_r2_test.
3. Async dispatch: AsyncDispatchWorker claims riders via FOR UPDATE SKIP LOCKED and expires timed-out offers.
4. Live tracking: POST /api/riders/:id/location (60s offline cutoff) and GET /api/orders/:id/track.
5. Grounded AI support: POST /api/support/ask reads DB state and classifies delay reasons without fabricating status.

## Trade-offs & Walkthrough Answers
- Double assignment prevention: FOR UPDATE SKIP LOCKED + transactional offer state checks + capacity guard trade peak throughput for strict consistency.
- Late accept after timeout: Expired/closed offers are rejected cleanly without reassigning a second rider.
- Scaling location writes: Redis GEO/TTL + async/batched persistence bounds write amplification at 50k+ orders/day.
