# Tomato Live

Spring Boot 4.2.1 (Java 24) backend for order lifecycle, idempotency, HMAC-signed payment webhooks, async rider dispatch (`FOR UPDATE SKIP LOCKED`), live tracking, grounded AI support, and OpenAPI docs (`/docs`).

## Setup
1. Ensure Java 24, Maven (or `./mvnw`), PostgreSQL 17.6, and Redis (Upstash TLS) are available.
2. Copy `.env.example` values into your environment variables.
3. Run:
   ```powershell
   .\mvnw.cmd spring-boot:run

cd D:\JAVA_SPRINGBOOT\Tution\tomato-live

@'
# Tomato Live

Spring Boot 4.2.1 (Java 24) backend for order lifecycle, idempotency, HMAC-signed payment webhooks, async rider dispatch (`FOR UPDATE SKIP LOCKED`), live tracking, grounded AI support, and OpenAPI docs (`/docs`).

## Setup
1. Ensure Java 24, Maven (or `./mvnw`), PostgreSQL 17.6, and Redis (Upstash TLS) are available.
2. Copy `.env.example` values into your environment variables.
3. Run:
   .\mvnw.cmd spring-boot:run
4. Open Swagger / OpenAPI UI at `http://localhost:8080/docs`.

## .env.example
SERVER_PORT=8080
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/tomato_live
DB_USERNAME=tomato_user
DB_PASSWORD=change_me
REDIS_HOST=localhost
REDIS_PORT=6379
REDIS_PASSWORD=
REDIS_SSL_ENABLED=false
JWT_SECRET=change_me_to_a_32_char_minimum_secret_key
PAYMENT_WEBHOOK_SECRET=whsec_aiopen_r2_test
EVAL_HOOKS_ENABLED=false

## Test Logins & Eval Actors
- Use `POST /api/auth/login` with seeded/test credentials to obtain a Bearer JWT.
- When `EVAL_HOOKS_ENABLED=true`, use `POST /api/eval/actors` to provision test customers, restaurants, and riders with tokens.

## Feature Status
- Auth & RBAC / OpenAPI (`/docs`): Implemented
- Orders & Idempotency (`Idempotency-Key`): Implemented
- Location Store & Offline Detection: Implemented
- Async Dispatch (`FOR UPDATE SKIP LOCKED`): Implemented
- Live Tracking & ETA: Implemented
- Payment Webhook (`X-Signature` HMAC-SHA256): Implemented
- Grounded AI Support (`/api/support/ask`): Implemented
- Rate Limiting (`180 req/min`): Implemented
- G2 Simulator (`scripts/simulate.ps1`): Implemented

## AI Usage Log
- Used AI assistance for architecture drafting, endpoint contract review, PowerShell simulation scripting, and documentation structuring; all backend code, locking queries, and verification runs were reviewed and tested locally.
