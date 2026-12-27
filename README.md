<div align="center">

# 🏦 Enterprise Banking & Transaction Management System

**A secure, microservice-based banking backend built with Java 21 and Spring Boot**

![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F?logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring%20Security-JWT%20RS256-6DB33F?logo=springsecurity&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8.4-4479A1?logo=mysql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-migrations-CC0200?logo=flyway&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![Tests](https://img.shields.io/badge/tests-56%20passing-brightgreen)
![Phase](https://img.shields.io/badge/Phase%201-complete-blue)

</div>

> ⚠️ **Simulated money only.** This is a learning/portfolio project. It never connects to real bank accounts, cards or payment networks.

**Current status: Phase 1 is complete** (auth-service + account-service). The later phases are listed in [PROJECT_PLAN.md](PROJECT_PLAN.md), and the design decisions are in [ARCHITECTURE.md](ARCHITECTURE.md).

## ✨ Highlights

- 🔐 **Authentication:**
  - register and login, with BCrypt-hashed passwords
  - RS256 JWT access tokens; public keys published at a JWKS endpoint
  - refresh tokens that rotate on every use; reusing an old one cancels the whole login session
- 🛡️ **Security:**
  - role-based access (CUSTOMER / ADMIN), checked on the server
  - a customer asking for another customer's account gets 404
  - account lockout after repeated failed logins, and rate limits on login, register and refresh
- 🏧 **Accounts:**
  - SAVINGS and CURRENT accounts with Luhn-checked 12-digit numbers
  - admin approval workflow, with a history of every status change
- 💰 **Money:** `BigDecimal` in code, `DECIMAL(19,4)` in the database, and amounts sent as strings in JSON (never floats).
- 📋 **Errors and logs:**
  - errors in the RFC 9457 JSON format, each with a request id
  - logs as structured JSON, with no passwords or tokens
- 🧪 **Testing:** unit tests, plus integration tests against a real MySQL database, plus a Postman collection.

## 🧭 Architecture

```mermaid
flowchart LR
    C[Client / Postman / Swagger] -->|/api/v1/auth/*| A[auth-service<br/>:8081]
    C -->|/api/v1/accounts/*<br/>/api/v1/admin/*| B[account-service<br/>:8082]
    B -.->|fetch public keys<br/>JWKS| A
    A --> DA[(auth_db<br/>MySQL)]
    B --> DB[(account_db<br/>MySQL)]
    style A fill:#6DB33F,color:#fff
    style B fill:#2F80ED,color:#fff
    style DA fill:#4479A1,color:#fff
    style DB fill:#4479A1,color:#fff
```

### Account approval flow

```mermaid
stateDiagram-v2
    [*] --> PENDING_APPROVAL: customer opens account
    PENDING_APPROVAL --> ACTIVE: admin approves
    PENDING_APPROVAL --> REJECTED: admin rejects (reason)
    ACTIVE --> INACTIVE: admin deactivates (reason)
    INACTIVE --> ACTIVE: admin reactivates
    REJECTED --> [*]
```

## 🗺️ Roadmap

| Phase | Scope | Status |
|---|---|---|
| 1 | Foundation, auth-service, account-service | ✅ Done |
| 2 | transaction-service: transfers, ledger, idempotency | ⏳ Planned |
| 3 | Kafka events + notification-service | ⏳ Planned |
| 4 | API gateway, discovery, Redis | ⏳ Planned |
| 5 | React + TypeScript frontend | ⏳ Planned |
| 6 | Observability, hardening, release | ⏳ Planned |

## Tech stack (Phase 1)

| Area | Tools |
|---|---|
| Language / framework | Java 21, Spring Boot 3.5, Spring Security 6 (OAuth2 resource server), Spring Data JPA / Hibernate |
| Database | MySQL 8.4, Flyway migrations |
| Auth | RS256 JWT access tokens + JWKS, rotating refresh tokens, BCrypt |
| API docs | springdoc OpenAPI / Swagger UI |
| Tests | JUnit 5, Mockito, AssertJ, Spring Security Test, Testcontainers, Postman/newman |
| Build / run | Maven (wrapper included), Docker, Docker Compose, GitHub Actions |

## Folder structure

```
enterprise-banking-system/
├── backend/
│   ├── pom.xml                  parent POM (modules, versions)
│   ├── mvnw, .mvn/              Maven wrapper (no Maven install needed)
│   ├── Dockerfile               one multi-stage image recipe for every service
│   ├── common-lib/              errors (RFC 9457), request id, CORS, JWT roles, paging
│   ├── auth-service/            :8081  register, login, refresh, logout, me, JWKS
│   ├── account-service/         :8082  accounts, balance, admin approval
│   ├── api-gateway/             Phase 4 placeholder
│   ├── discovery-server/        Phase 4 placeholder
│   ├── transaction-service/     Phase 2 placeholder
│   └── notification-service/    Phase 3 placeholder
├── frontend/                    Phase 5 placeholder
├── infrastructure/
│   ├── mysql/init/              creates schemas + per-service users (Docker)
│   ├── scripts/                 local-mysql.sh, generate-jwt-key.sh, smoke-test.sh
│   └── keys/                    JWT private key (git-ignored)
├── docs/postman/                Phase 1 Postman collection + environment example
├── .github/workflows/ci.yml
├── docker-compose.yml
├── .env.example
├── PROJECT_PLAN.md
└── ARCHITECTURE.md
```

Each service follows the same package layout: `config`, `domain` (entities), `repository`, `dto`, `mapper`, `service` (interface + impl), `web` (controllers), plus `db/migration` for Flyway.

## Setup

### Option A: Docker Compose (simplest)

Requirements: Docker Desktop and `openssl`.

```bash
cp .env.example .env                        # then set the passwords in .env
./infrastructure/scripts/generate-jwt-key.sh
docker compose up --build
```

> Note: the Docker setup has not been run on the development machine yet, because Docker was not installed there. The CI workflow builds both images on every push. The services were verified with Option B.

### Option B: Run locally without Docker

Requirements: JDK 21, MySQL 8.4, `openssl`.

1. **Configure.**
   ```bash
   cp .env.example .env
   ./infrastructure/scripts/generate-jwt-key.sh   # writes infrastructure/keys/jwt-private.pem (mode 600)
   ```
   Then edit `.env`:
   - Set real passwords.
   - Set `JWT_PRIVATE_KEY_PATH` to the **absolute** path of the generated key.
   - Set `ADMIN_BOOTSTRAP_EMAIL` and `ADMIN_BOOTSTRAP_PASSWORD`. This first admin is created at startup.

2. **Start MySQL** and create the schemas and users. Pick one way:
   - Run `./infrastructure/scripts/local-mysql.sh init`. It uses the official MySQL tarball; set `MYSQL_HOME` to its folder.
   - Or, on any MySQL 8.4, run the SQL inside `infrastructure/mysql/init/01-create-databases.sh` with your own passwords.

   ```bash
   ./infrastructure/scripts/local-mysql.sh start | stop | status
   ```

3. **Build and test.** Run the commands from `backend/`:
   ```bash
   cd backend
   ./mvnw -B test       # unit tests only
   ./mvnw -B verify     # unit + integration tests (real MySQL) + jars
   ```

4. **Run.** Start both services from the repository root, so each one finds `.env`:
   ```bash
   java -jar backend/auth-service/target/auth-service-0.1.0-SNAPSHOT.jar
   java -jar backend/account-service/target/account-service-0.1.0-SNAPSHOT.jar
   ```
   Or, during development:
   ```bash
   cd backend && ./mvnw -pl auth-service spring-boot:run
   ```

#### Where the integration tests get MySQL

The `*IT` tests need a real MySQL 8.4. They pick one in this order:
1. If `TEST_MYSQL_JDBC_BASE`, `TEST_MYSQL_USER` and `TEST_MYSQL_PASSWORD` are set in the environment or `.env`, they use that server, with the schemas `auth_it` and `account_it`.
2. Otherwise, they use a Testcontainers `mysql:8.4` (needs Docker).
3. If neither is available, they are **skipped**. Maven shows them as skipped, not passed.

### URLs

| What | URL |
|---|---|
| Auth Swagger UI | http://localhost:8081/swagger-ui.html |
| Account Swagger UI | http://localhost:8082/swagger-ui.html |
| JWKS (public keys) | http://localhost:8081/.well-known/jwks.json |
| Health | http://localhost:8081/actuator/health, http://localhost:8082/actuator/health |

## API (Phase 1)

All bodies are JSON. Errors are `application/problem+json`, with a stable `code`, a `requestId` and (on validation errors) `fieldErrors`.

| Method | Path | Who | Result |
|---|---|---|---|
| POST | `/api/v1/auth/register` | public | 201 user (always role CUSTOMER) |
| POST | `/api/v1/auth/login` | public | 200 `{accessToken, refreshToken, tokenType, expiresIn, user}` |
| POST | `/api/v1/auth/refresh` | public (refresh token) | 200 new token pair; old refresh token revoked |
| POST | `/api/v1/auth/logout` | bearer | 204; refresh token family revoked |
| GET | `/api/v1/auth/me` | bearer | 200 current user |
| GET | `/.well-known/jwks.json` | public | public signing keys |
| POST | `/api/v1/accounts` | CUSTOMER | 201 account in `PENDING_APPROVAL` |
| GET | `/api/v1/accounts` | CUSTOMER/ADMIN | caller's accounts |
| GET | `/api/v1/accounts/{accountId}` | owner or ADMIN | details (404 for other customers) |
| GET | `/api/v1/accounts/{accountId}/balance` | owner or ADMIN | `{availableBalance: "0.00", currency, status, asOf}` |
| PATCH | `/api/v1/admin/accounts/{accountId}/status` | ADMIN | approve / reject / deactivate / reactivate; `reason` required for REJECTED/INACTIVE |
| GET | `/api/v1/admin/accounts?status=&customerId=&page=&size=` | ADMIN | paged search; approval queue |

Example:
```bash
curl -s -X POST localhost:8081/api/v1/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"asha@example.com","password":"Str0ng-Passw0rd!","fullName":"Asha Rao"}'
TOKEN=$(curl -s -X POST localhost:8081/api/v1/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"asha@example.com","password":"Str0ng-Passw0rd!"}' | python3 -c 'import sys,json;print(json.load(sys.stdin)["accessToken"])')
curl -s -X POST localhost:8082/api/v1/accounts -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"accountType":"SAVINGS","nickname":"Salary"}'
```

## Database schema (Phase 1)

There are two schemas, and each service has its own MySQL user that can only reach its own schema.

**auth_db**
- `users`:
  - `id` CHAR(36) PK
  - `email` UNIQUE
  - `password_hash` (BCrypt)
  - `full_name`, `phone`
  - `role` CUSTOMER|ADMIN
  - `status` ACTIVE|DISABLED
  - `failed_login_attempts`, `locked_until`, `last_login_at`
  - timestamps, `version`
- `refresh_tokens`:
  - `id` PK
  - `user_id` FK→users
  - `token_hash` CHAR(64) UNIQUE (SHA-256; the raw token is never stored)
  - `family_id`
  - `expires_at`, `revoked_at`, `replaced_by_id`

**account_db**
- `accounts`:
  - `id` PK
  - `account_number` UNIQUE (12 digits, Luhn)
  - `customer_id`
  - `holder_name`
  - `account_type` SAVINGS|CURRENT
  - `status` PENDING_APPROVAL|ACTIVE|INACTIVE|REJECTED
  - `currency`
  - `balance` DECIMAL(19,4) with `CHECK >= 0`
  - `nickname`
  - `status_reason`
  - `approved_at`, `approved_by`
  - timestamps, `version`
- `account_status_history`: audit of every status change (from, to, changed_by, reason, changed_at)

The full DDL is in `backend/*/src/main/resources/db/migration/`.

## Verification

All of these checks run on a local MySQL 8.4.11 with JDK 21.

**Automated tests:** `./mvnw -B verify`

| Module | Unit tests | Integration tests (real MySQL) |
|---|---|---|
| auth-service | 28 | 6 |
| account-service | 15 | 7 |

**Live API check:** `infrastructure/scripts/smoke-test.sh`, with both services running. It makes 31 checks:
- the full auth lifecycle
- refresh-token reuse detection
- account opening and admin approval
- 401, 403 and 404 rules
- CORS
- the rate limit (429)

**Postman:** run `docs/postman/ebank-phase1.postman_collection.json` with newman:
```bash
npx newman run docs/postman/ebank-phase1.postman_collection.json \
  --env-var adminEmail=<ADMIN_BOOTSTRAP_EMAIL> --env-var adminPassword=<ADMIN_BOOTSTRAP_PASSWORD>
```
In Postman itself, import the collection and `docs/postman/ebank-local.postman_environment.example.json`, fill in the admin values, then run the folders in order. The tokens are saved automatically. Wait about a minute between full runs, because the auth rate limit is 10 requests per minute per IP.

## Security notes

- No secrets in code. Configuration comes from `.env` or environment variables. `.env` and the keys are git-ignored.
- Passwords are stored as BCrypt hashes. Refresh tokens are stored only as SHA-256 hashes.
- Passwords and tokens are never logged. Logs are JSON with a request id.
- Authorization is enforced on the server and denies by default. Customers can only see their own accounts.
- Auth endpoints are rate-limited. Accounts are locked after repeated failed logins.

## Known limitations (Phase 1)

- Docker Compose and the Testcontainers path have not been run on the development machine (Docker was not installed). CI covers both.
- In the Docker setup, the JWT key is mounted as a secret. On Linux hosts the file must be readable by the container user. As an alternative, put the PEM text in `JWT_PRIVATE_KEY`.
- An access token stays valid until it expires (15 minutes), even after logout. The Redis deny-list comes in Phase 4.
- The rate limiter is in memory, so the limit applies per service instance. Phase 4 moves it to Redis.
- Balances stay `0.00` until money movement arrives in Phase 2. There is no gateway yet, so the services are called on their own ports.
