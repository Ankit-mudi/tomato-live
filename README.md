# Tomato Live — Order Dispatch & Live Tracking Backend

Production-oriented backend for **Tomato Live**, designed to handle high-volume food delivery operations (50,000+ orders/day in a single city): idempotent order creation, strict state transitions, HMAC-verified payment webhooks, async rider dispatch with pessimistic locking, real-time tracking, grounded AI support, rate limiting, and evaluation hooks.

## Tech Stack
- **Runtime & Framework:** Java 24, Spring Boot 4.2.1, Spring Web, Spring Data JPA, Spring Security (JWT)
- **Database:** PostgreSQL 17.6 (transactional state, audit events, `FOR UPDATE SKIP LOCKED`)
- **Cache / Geo Store:** Redis (Upstash TLS supported) for location/GEO coordination
- **API Documentation:** Springdoc OpenAPI / Swagger UI (`/docs`)

## Architecture Overview
- **Single Deployable, Modular Packages:**
  - `auth` & `security`: JWT authentication, RBAC (`CUSTOMER`, `RESTAURANT`, `RIDER`, `ADMIN`), consistent error responses
  - `orders`: Idempotent order creation, state machine transitions, immutable `order_events`
  - `payments`: Raw-body HMAC-SHA256 webhook verification, replay protection, idempotent payment processing
  - `dispatch`: `AsyncDispatchWorker` polling `READY` orders off the HTTP thread, offer TTL/expiry, atomic accept & capacity checks
  - `tracking`: High-frequency rider location pings, offline eviction rules, real-time order tracking (`/api/orders/:id/track`)
  - `support`: Grounded order Q&A and delay classification from live DB records
  - `common`: `RateLimitFilter` (180 req/min), `ApiException`, `GlobalExceptionHandler`
  - `eval`: Environment-flagged actor/token seeding hook for automated grading

## API Contract & Endpoints

### Core & Tracking
- `POST /api/orders` — Create order (requires `Idempotency-Key` header; returns `id`, `status`, `total`)
- `GET /api/orders/:id` — Fetch order details (`id`, `status`, `total`, assignment metadata)
- `POST /api/orders/:id/status` — Advance/transition order state (`PLACED` → `ACCEPTED` → `READY` → `PICKED_UP` → `DELIVERED`, plus cancellation rules)
- `GET /api/orders/:id/track` — Real-time order tracking stream (SSE / documented channel) with rider location, status, and ETA

### Riders & Dispatch
- `POST /api/riders/:id/location` — Ingest rider GPS ping (5s cadence; 60s inactivity offline handling)
- `GET /api/riders/:id/offers` — List pending dispatch offers: `{"offers": [{"offer_id", "order_id"}]}`
- `POST /api/riders/:id/offers/:offerId/accept` — Atomically accept offer (enforces TTL expiry, no double assignment, rider capacity)

### Payments, Support & Docs
- `POST /api/payments/webhook` — Signed webhook (`X-Signature: t=<unix_seconds>,v1=<hex_hmac_sha256>`)
- `POST /api/support/ask` — Grounded order status & delay classification (`ON_TRACK`, `PAYMENT_PENDING`, `KITCHEN_DELAY`, `RIDER_UNAVAILABLE`, `IN_TRANSIT`, `CLOSED`)
- `/docs` — OpenAPI / Swagger UI

### Evaluation Test Hook
- `POST /api/eval/actors` (enabled via env flag) — Seeds riders/restaurants/customers with `rider_capacity` and returns JWT tokens.

## Milestones & Bonus Coverage
- **M1 Auth & Roles:** JWT auth, role checks, validation, unified error payload.
- **M2 Order State Machine:** Legal transitions only, cancellation rules, idempotent order creation.
- **M3 Rider Locations:** High-frequency ingestion, Redis/GEO backing, 60s offline detection.
- **M4 Async Dispatch:** Off-request worker, radius/availability selection, 30s offer window & expiry, race safety.
- **M5 Live Tracking:** Real-time order stream with status, rider coordinates, and ETA.
- **M6 Payments:** Signature verification (`t.<raw_body>`), replay/forgery rejection, idempotent acceptance gating.
- **M7 AI Support:** DB-grounded answers (no invented statuses) and ops delay classification.
- **Bonus & Engineering:** Rate limiting (`X-RateLimit-Limit: 180`), OpenAPI `/docs`, `ARCHITECTURE.md`, and simulator script (`scripts/simulate.ps1`).

## Environment Variables
| Variable | Purpose | Example / Notes |
| --- | --- | --- |
| `PAYMENT_WEBHOOK_SECRET` | HMAC-SHA256 webhook signing secret | `whsec_aiopen_r2_test` |
| `REDIS_HOST` | Redis hostname | `causal-scorpion-240378.upstash.io` |
| `REDIS_PORT` | Redis port | `6379` |
| `REDIS_PASSWORD` | Redis auth token/password | `<upstash-password>` |
| `REDIS_SSL_ENABLED` | Enable TLS for Redis | `true` |
| `SPRING_DATASOURCE_URL` | PostgreSQL JDBC URL | `jdbc:postgresql://localhost:5432/tomato_live` |
| `SPRING_DATASOURCE_USERNAME` | DB username | `postgres` |
| `SPRING_DATASOURCE_PASSWORD` | DB password | `<db-password>` |

## Local Build & Run (PowerShell)
```powershell
cd D:\JAVA_SPRINGBOOT\Tution\tomato-live
.\mvnw.cmd -o -DskipTests package

$env:JAVA_HOME = "C:\Program Files\Java\jdk-24"
$env:REDIS_HOST = "causal-scorpion-240378.upstash.io"
$env:REDIS_PORT = "6379"
$env:REDIS_PASSWORD = "<your-redis-password>"
$env:REDIS_SSL_ENABLED = "true"
$env:PAYMENT_WEBHOOK_SECRET = "whsec_aiopen_r2_test"

$jar = Get-ChildItem target\*.jar \vert{} Where-Object {$_.Name -notmatch "original" } | Select-Object -First 1
& "$env:JAVA_HOME\bin\java.exe" -jar $jar.FullName