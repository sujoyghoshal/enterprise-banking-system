# Project Plan — Enterprise Banking & Transaction Management System

Simulated money only. No real bank accounts, cards or payment networks are ever connected.

Each phase is finished only when its code is built, its tests pass and its APIs have been checked against running services.

| Phase | Scope | Status |
|---|---|---|
| 1 | Foundation, auth-service, account-service | **Done and verified** (see README "Verification") |
| 2 | transaction-service | Not started |
| 3 | Events and notification-service | Not started |
| 4 | api-gateway, discovery-server, Redis | Not started |
| 5 | Frontend (React) | Not started |
| 6 | Hardening, observability, release | Not started |

---

## Phase 1 — Foundation, authentication, accounts ✅

**Foundation**
- Maven multi-module build (Java 21, Spring Boot 3.5, Spring Cloud BOM ready for Phase 4)
- `common-lib`: RFC 9457 error responses, request-id filter, JSON logs, CORS, JWT role mapping, issuer/audience checks
- One MySQL schema per service, managed by Flyway (Hibernate only validates)
- `.env`-driven config with no secrets in code, OpenAPI/Swagger UI, Dockerfile, Docker Compose, GitHub Actions CI

**auth-service**
- Register, login, refresh, logout, me
- BCrypt (cost 12), strong-password policy, duplicate-email check
- RS256 access tokens (15 min) with a public JWKS
- Opaque refresh tokens: stored hashed, rotated on use, reuse revokes the whole family
- Account lockout after repeated failures; per-IP rate limit on auth endpoints
- CUSTOMER/ADMIN roles; admin created only by environment bootstrap

**account-service**
- Open a SAVINGS/CURRENT account: unique 12-digit Luhn-checked number, starts as `PENDING_APPROVAL`
- List own accounts, details, balance; ownership enforced (other customers get 404)
- Admin: approval queue, approve/reject/deactivate/reactivate via a status state machine with an audit history
- Optimistic locking, per-customer account limit, BigDecimal money

## Phase 2 — transaction-service
- Deposit and withdrawal (simulated), internal transfer between accounts
- Mandatory `Idempotency-Key` header; replayed requests return the original result
- Double-entry ledger (`ledger_entries`): every transfer is a debit plus a credit; balances are derived from or reconciled against the ledger
- Concurrency: pessimistic locks taken in a fixed account order (no deadlocks); limits per transaction and per day
- Transaction history with filtering and pagination; statements
- Account balance ownership: decide whether balances move to transaction-service or account-service exposes an internal, service-authenticated balance API (see ARCHITECTURE.md, open question)
- Fraud rule placeholders (velocity, amount thresholds)

## Phase 3 — Events and notifications
- Kafka (Compose); outbox pattern in account and transaction services so events are never lost
- Events: `AccountOpened`, `AccountStatusChanged`, `TransactionCompleted`, `TransactionFailed`
- notification-service consumes the events and records or "sends" simulated notifications (email/SMS stubs), with retries and a dead-letter topic

## Phase 4 — Edge and platform
- discovery-server (Eureka) and api-gateway (Spring Cloud Gateway) as the single public entry point
- Redis: distributed rate limiting (replacing the in-memory limiter), access-token deny-list for instant logout, caching
- Service-to-service authentication (client-credentials tokens)

## Phase 5 — Frontend
- React + Vite + TypeScript + Tailwind
- Customer portal: login, accounts, balances, transfers, history
- Admin portal: approval queue, account management, user management
- Access token kept in memory and refreshed silently; no tokens in localStorage

## Phase 6 — Hardening and release
- Observability: Micrometer metrics, Prometheus/Grafana, distributed tracing
- Security review: dependency scanning, OWASP ZAP baseline, secrets scanning in CI
- Load tests on transfer paths; backup/restore runbook
- Container image publishing and a deployment guide
