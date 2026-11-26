# StockLock

StockLock is a Spring Boot inventory and reservation API with a React + TypeScript frontend in `frontend/`. PostgreSQL is authoritative for stock and reservation state; Redis is an optional cache. Compose runs PostgreSQL, Redis, and the backend; the frontend runs separately with Vite.

## Prerequisites

- Java 21 JDK and Maven 3.x for local Maven commands.
- Docker Desktop with the Linux container engine and Docker Compose for the container workflow.
- Node.js and npm for the frontend.
- This project has no Maven Wrapper. Installation and Windows environment setup steps are in [implementation status](docs/implementation-status.md).

Java 21, Maven 4.0.0-rc-7, Docker Desktop, Node.js, and npm have been used to verify this project. See [implementation status](docs/implementation-status.md) for exact backend, frontend, Docker, and runtime verification results.

## Start the backend stack with Docker Compose

From the project root in PowerShell:

```powershell
if (-not (Test-Path '.env')) { Copy-Item .env.example .env } else { Write-Output '.env exists; preserve it and edit only if needed' }
notepad .env
docker compose config
docker compose up --build -d
docker compose ps
docker compose logs --follow backend
Invoke-RestMethod http://localhost:8080/actuator/health
```

Replace the placeholder database password and JWT key in `.env` before starting. Use a random JWT key of at least 32 bytes. `.env` is ignored by Git and values are passed to containers at runtime; they are not baked into the backend image. The sample values are for local development only.

Compose starts PostgreSQL 16, Redis 7, and the Spring Boot backend. PostgreSQL data is kept in the named `stocklock-postgres-data` volume. `docker compose down` stops the services while retaining that volume. The frontend is started separately:

```powershell
npm --prefix frontend install
npm --prefix frontend run dev
```

Open `http://localhost:5173`; its API base defaults to `http://localhost:8080/api/v1`. The client can be configured with `VITE_API_BASE_URL` in `frontend/.env.local`.

Before starting Compose, inspect any existing project PostgreSQL volume and do not attach to it if its contents are uncertain. The verification steps are in [implementation status](docs/implementation-status.md). Never use `docker compose down --volumes` for routine shutdown.

Flyway applies `V1`, `V2`, and `V3` at backend startup. Compose explicitly activates the `dev` profile, which seeds development data. No development profile is implicit when running the application directly. A startup guard reconciles the known seed accounts with the active profile even if V3 was applied earlier. Use the `prod` profile only with explicitly configured database credentials, a real `JWT_SECRET`, and a deliberately configured `CORS_ALLOWED_ORIGINS` allowlist.

## API contract (derived from source; runtime unverified)

The base URL for the local frontend is `http://localhost:8080/api/v1`. Development CORS permits `http://localhost:3000` and `http://localhost:5173`; send `Authorization`, `Content-Type`, and, for reservation creation, `Idempotency-Key`.

Successful and handled error responses use `ApiResponse`: `success`, optional `message`, optional `data`, and `timestamp`. Paged endpoints return `data` as `PagedResponse` with `content`, `page`, `size`, `totalElements`, `totalPages`, and `last`. Null envelope fields are omitted. Runtime verification status is recorded in [implementation status](docs/implementation-status.md).

| Method and path | Access | Request | Success response |
|---|---|---|---|
| `POST /auth/register` | Public | `username` (nonblank, max 50), `email` (valid, max 255), `password` (8–72 chars) | `201`; auth data: `accessToken`, `tokenType`, `expiresInMs`, `username`, `role` |
| `POST /auth/login` | Public | `username`, `password` (both nonblank) | `200`; same auth data |
| `GET /products?page=0&size=20` | Public | Optional page/size; sorted by name | `200`; page of `ProductDto` |
| `GET /products/{id}` | Public | None | `200` `ProductDto`, or `404`; source lookup can return inactive products by ID |
| `POST /products` | ADMIN | `sku` (nonblank, max 50), `name` (nonblank, max 255), `price` (required, nonnegative), optional `description`, `imageUrl` (max 512), `active` (defaults true) | `201` `ProductDto` |
| `PUT /products/{id}` | ADMIN | Optional product fields; price nonnegative, name max 255, image URL max 512 | `200` `ProductDto` |
| `GET /products/{productId}/inventory` | Public | None | `200` `InventoryDto` |
| `PUT /products/{productId}/inventory` | ADMIN | `totalQuantity` (required, nonnegative) | `200` `InventoryDto` |
| `POST /reservations` | Authenticated | `Idempotency-Key` (nonblank, max 255); JSON `{"productId":1,"quantity":1}` (`productId` required, `quantity` positive) | `201` `ReservationDto`; identical key/payload replays the reservation |
| `GET /reservations?page=0&size=20` | Authenticated | Page ≥ 0, size 1–100 | `200`; caller's reservations sorted newest first |
| `GET /reservations/{id}` | Authenticated owner | UUID path ID | `200` `ReservationDto`; missing or non-owned IDs return `404` |
| `POST /reservations/{id}/confirm` | Authenticated owner | UUID path ID | `200` `ReservationDto`; an expired pending reservation is released and returned as `EXPIRED` |
| `POST /reservations/{id}/cancel` | Authenticated owner | UUID path ID | `200` `ReservationDto` |

`ProductDto` contains `id`, `sku`, `name`, `description`, `price`, `imageUrl`, `active`, `createdAt`, and `updatedAt`. `InventoryDto` contains `id`, `productId`, product name/SKU, `totalQuantity`, `availableQuantity`, `reservedQuantity`, `soldQuantity`, and `updatedAt`. `ReservationDto` contains `id`, product ID/SKU/name, `quantity`, `status` (`PENDING`, `CONFIRMED`, `CANCELLED`, `EXPIRED`), `expiresAt`, `createdAt`, and `updatedAt`. Password hashes and JWT signing secrets are not response fields.

Handled status codes include `400` for DTO/parameter validation, `401` for missing/invalid authentication or bad login, `403` for role/ownership failures on reservation mutations, `404` for missing resources, and `409` for duplicate registration/idempotency conflicts, insufficient stock, invalid reservation transitions, or database uniqueness conflicts. A non-owned reservation read returns `404`, while confirm/cancel ownership failures return `403`. Framework-level malformed JSON, missing headers, and path conversion errors do not all have explicit envelope handlers and need runtime/API-client verification.

API docs are served at `/api-docs` and `/swagger-ui.html`; health is at `/actuator/health`.

## Run backend checks

With Docker Desktop running, from the project root, run the full backend verification:

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
$env:PATH = "$env:JAVA_HOME\bin;C:\Users\divya\AppData\Local\Programs\DockerDesktop\resources\bin;$env:PATH"
& "C:\apache-maven-4.0.0-rc-7-bin\apache-maven-4.0.0-rc-7\bin\mvn.cmd" -f backend\pom.xml verify
```

The POM configures Surefire and Failsafe. Surefire uses its standard `*Test` naming patterns for unit tests. Failsafe runs at `integration-test` and `verify`, and discovers `ReservationConcurrencyIT` by its `*IT` suffix. Its test JVM pins Docker API 1.44 to support current Docker Desktop engines.

The explicit-path full `verify` command completed successfully: compilation passed, 7 unit tests and 7 PostgreSQL integration tests passed, including the 100-request/10-unit no-oversell scenario. This result was verified on Java 21, Maven 4.0.0-rc-7, and Docker Desktop 4.99.0.

The focused cache unit test can be run with:

```powershell
mvn -f backend\pom.xml -Dtest=CacheRedisFailureTest test
```

To run the backend from Maven against the PostgreSQL and Redis containers, start dependencies and set the variables from `.env` in the current PowerShell session before running `spring-boot:run`. Docker Compose reads `.env` automatically; Maven does not.

```powershell
docker compose up -d postgres redis
$env:SPRING_PROFILES_ACTIVE = "dev"
$env:DB_HOST = "localhost"
$env:DB_PORT = "5432"
$env:DB_NAME = "<DB_NAME from .env>"
$env:DB_USERNAME = "<DB_USERNAME from .env>"
$env:DB_PASSWORD = "<DB_PASSWORD from .env>"
$env:REDIS_HOST = "localhost"
$env:REDIS_PORT = "6379"
$env:JWT_SECRET = "<JWT_SECRET from .env>"
mvn -f backend\pom.xml spring-boot:run
```

For architecture, lifecycle, correctness assumptions, and the exact concurrency assertion, see [architecture](docs/architecture.md), [concurrency design](docs/concurrency-design.md), [security](docs/security.md), and [load testing](docs/load-testing.md).

## Stop services

```powershell
docker compose down
```

This keeps the PostgreSQL data volume. Do not add `--volumes` unless you intentionally want to permanently remove local database data.
