# Architecture — Tomato Live

## System Topology
- **API & Worker Service:** Spring Boot 4.2.1 (Java 24) single deployable containing modular packages (`auth`, `security`, `orders`, `payments`, `dispatch`, `tracking`, `support`, `eval`, `common`).
- **Relational Store:** PostgreSQL 17.6 for `users`, `orders`, `order_events`, `idempotency_keys`, `payment_events`, `riders`, and `dispatch_offers`.
- **Geo & Cache Layer:** Redis (Upstash TLS) for low-latency rider location/GEO operations.
- **API Contract & Docs:** OpenAPI / Swagger UI exposed at `/docs`.

## Core Flows
1. **Order Creation & Idempotency (M2):** `POST /api/orders` requires `Idempotency-Key` so retries return the original order without duplicates. State transitions enforce `PLACED -> ACCEPTED -> READY -> PICKED_UP -> DELIVERED` (plus cancellation rules) and append audit records to `order_events`.
2. **Payment Webhooks (M6):** `POST /api/payments/webhook` validates `X-Signature: t=<unix>,v1=<hex>` using HMAC-SHA256 over `<t>.<raw_body>`, rejects forged/replayed events, and deduplicates by event `id`.
3. **Async Dispatch (M4):** `AsyncDispatchWorker` polls `READY` orders outside the HTTP request path, selects available riders via PostgreSQL native `FOR UPDATE SKIP LOCKED`, creates `PENDING` offers with TTL expiry, and marks timed-out offers `EXPIRED`.
4. **Live Tracking (M3 / M5):** `POST /api/riders/:id/location` ingests GPS pings; riders silent for 60s are treated as offline. `GET /api/orders/:id/track` provides real-time status, rider location, and ETA updates.
5. **Grounded AI Support (M7):** `POST /api/support/ask` queries live DB entities (`orders`, `order_events`, `dispatch_offers`) and classifies delays (`ON_TRACK`, `PAYMENT_PENDING`, `KITCHEN_DELAY`, `RIDER_UNAVAILABLE`, `IN_TRANSIT`, `CLOSED`) without fabricating state.
6. **Rate Limiting (Bonus):** `RateLimitFilter` enforces a per-client sliding/minute cap (`180` req/min) with `X-RateLimit-Limit` and `X-RateLimit-Remaining` headers (`429` on excess).

## Walkthrough Answers
- **Preventing double assignment:** Native DB row locking (`FOR UPDATE SKIP LOCKED`), transactional offer-acceptance state checks, rider foreign-key integrity (`users`), and rider capacity enforcement ensure one order never goes to two riders.
- **Late accept after timeout:** Once an offer transitions to `EXPIRED` (or is already accepted/closed), acceptance is rejected cleanly and does not reassign a second rider.
- **Scaling location writes:** Separate ingestion path, short-TTL/GEO-indexed Redis updates, batched/async persistence where needed, and 60s inactivity eviction keep write amplification bounded at 50k+ orders/day.
