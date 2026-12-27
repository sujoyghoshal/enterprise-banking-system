# Architecture

Status: covers Phase 1 (auth-service, account-service, common-lib). Later services are described in [PROJECT_PLAN.md](PROJECT_PLAN.md).

```
             Browser / Postman
               |          |
     /api/v1/auth/*    /api/v1/accounts/*, /api/v1/admin/*
               |          |
        +-------------+   JWKS (public keys)   +-----------------+
        | auth-service| <--------------------- | account-service |
        |    :8081    |                        |      :8082      |
        +------+------+                        +--------+--------+
               |                                        |
         auth_db (MySQL)                         account_db (MySQL)
         user: auth_user                         user: account_user
```

Phase 4 puts an api-gateway in front. Until then each service is called directly.

## Decisions

### 1. Database per service, Flyway owns the schema
- Each service has its own schema and its own MySQL user. That user can only reach its own schema, so services cannot read each other's tables.
- `accounts.customer_id` is the auth user id. There is deliberately no foreign key across services.
- Flyway migrations (`src/main/resources/db/migration`) are the only way the schema changes. Hibernate runs with `ddl-auto=validate`, so a mismatch fails at startup instead of silently changing tables.
- IDs are UUIDs stored as `CHAR(36)`. That is readable in SQL tools and never guessable in URLs.

### 2. JWT: RS256 access tokens + JWKS
- auth-service signs access tokens with an RSA private key (at least 2048 bits, PKCS#8). The key comes from `JWT_PRIVATE_KEY` (PEM text) or `JWT_PRIVATE_KEY_PATH`.
- A throw-away key is allowed only when `JWT_ALLOW_EPHEMERAL_KEY=true` (tests/dev).
- Other services only hold the public key. They fetch it from `GET /.well-known/jwks.json`, so no shared secret is copied between services. The `kid` is the key thumbprint, which allows key rotation later.
- Claims:
  - `iss=ebank-auth-service`, `aud=ebank-api`: both are validated by every service
  - `sub` = user id
  - `email`, `name`, `roles`
- Lifetime: 15 minutes.
- Why asymmetric: a compromised resource service cannot mint tokens.

### 3. Refresh tokens: opaque, hashed, rotated, reuse detection
- A refresh token is 256 random bits (base64url). Only its SHA-256 hash is stored, so a database leak does not give working tokens.
- Each login starts a token *family*. `/refresh` revokes the presented token and issues a new one in the same family.
- A revoked token that is presented again means it was stolen, so the whole family is revoked (`REFRESH_TOKEN_REUSED`).
- The lookup takes a row lock (`PESSIMISTIC_WRITE`), so two parallel refreshes cannot both succeed.
- `/logout` revokes the family. Expired tokens are deleted by a daily job.
- Known limit: a 15-minute access token stays valid until it expires. A Redis deny-list is planned for Phase 4.

### 4. Password and login protection
- Passwords:
  - BCrypt with cost 12
  - policy: 10–72 bytes (72 is BCrypt's limit); upper case, lower case, digit and symbol; no leading/trailing spaces
- Login failure always returns the same `INVALID_CREDENTIALS` message. For unknown emails a dummy BCrypt check runs, so response time does not reveal which emails exist.
- 5 failed logins lock the account for 15 minutes (configurable).
- Per-IP fixed-window rate limit (default 10 requests/minute) on register, login and refresh. Over the limit: `429` + `Retry-After`. It is in-memory, so it is per instance; Redis replaces it in Phase 4.
- Admins cannot self-register. Registration always creates `CUSTOMER`. The first admin is created at startup from `ADMIN_BOOTSTRAP_*` only if no admin exists.

### 5. Authorization is server-side and default-deny
- The `roles` claim is mapped to `ROLE_CUSTOMER` / `ROLE_ADMIN`.
- URL rules:
  - `/api/v1/admin/**` needs ADMIN
  - `/api/v1/**` needs an authenticated CUSTOMER or ADMIN
  - everything else is denied
- Method rules (`@PreAuthorize`): only customers can open accounts; admin controllers are ADMIN-only at class level.
- Ownership is checked in the service layer. A customer asking for someone else's account gets **404, not 403**, so account ids cannot be probed.

### 6. Account rules
- Account number: 12 digits = bank prefix `50` + 9 `SecureRandom` digits + Luhn check digit (catches typos when transfers arrive in Phase 2). Uniqueness is checked before insert and also enforced by a unique key.
- Status machine:

  | From | Allowed to |
  |---|---|
  | `PENDING_APPROVAL` | `ACTIVE`, `REJECTED` |
  | `ACTIVE` | `INACTIVE` |
  | `INACTIVE` | `ACTIVE` |
  | `REJECTED` | — (final) |

- Moving to `REJECTED` or `INACTIVE` needs a reason. Every change is written to `account_status_history` (who, when, from, to, reason).
- Concurrent admin edits: `@Version` optimistic locking, so the second edit gets `409 CONCURRENT_MODIFICATION`.
- A customer may hold at most `ACCOUNTS_MAX_PER_CUSTOMER` (default 5) accounts. Rejected accounts do not count.
- `holder_name` is copied from the token's `name` claim when the account is opened.

### 7. Money
- `BigDecimal` everywhere, never `float`/`double`.
- Database: `DECIMAL(19,4)` with a `CHECK (balance >= 0)`.
- API: amounts are JSON **strings** with 2 decimals (`"0.00"`, rounded HALF_EVEN), so JavaScript clients never turn them into floating point.
- Currency is `INR`. Phase 1 has no money movement; balances change only in Phase 2.

### 8. Errors, validation, logging
- Every error is RFC 9457 `application/problem+json` with:
  - a stable machine `code`
  - `timestamp` and `requestId`
  - `fieldErrors` for validation errors
- Unexpected errors return a generic 500. Stack traces are never sent to clients.
- All request bodies use Bean Validation. Bad UUIDs, bad enums and malformed JSON return 400.
- Logs are structured JSON (ECS by default, `LOG_FORMAT`). An `X-Request-Id` (from the client after sanitising, or generated) goes into every log line and response.
- Passwords, tokens and request bodies are never logged. DTO `toString()` methods mask secrets.
- SQL injection: only Spring Data derived queries and parameterised JPQL; no string-built SQL.

### 9. CORS
- Exact origins from `CORS_ALLOWED_ORIGINS` (no wildcards); credentials are off because tokens travel in the `Authorization` header.
- The bean is matched **by name**, because Spring MVC's `HandlerMappingIntrospector` is also a `CorsConfigurationSource`. A type-based condition skipped the real configuration and every browser preflight was rejected. The live verification caught this, and an integration test now covers it.

### 10. Shared code is small on purpose
- `common-lib` holds only cross-cutting web/security code:
  - errors
  - request id
  - CORS
  - JWT role conversion
  - `AuthenticatedUser`
  - `PageResponse`
- It contains no domain entities, so services stay independently deployable.

### 11. Testing
- Unit tests (JUnit 5, Mockito, AssertJ) cover services, policies and generators.
- Integration tests (`*IT`, failsafe) start the full Spring context against **real MySQL 8.4** and run the real Flyway migrations. The database is chosen in this order:
  1. `TEST_MYSQL_*` set (environment or `.env`): that server, in `*_it` schemas
  2. otherwise, Docker available: Testcontainers `mysql:8.4` (this is what CI uses)
  3. neither: the ITs are **skipped**, never reported as passed
- Postman collection + newman for black-box checks against running services.

## Open questions for Phase 2
- Balance ownership: either transaction-service owns balances (account-service keeps metadata), or account-service exposes a service-authenticated balance-update API. A ledger in transaction-service plus outbox events is the current preference.
