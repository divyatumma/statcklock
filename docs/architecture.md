# Architecture

## Components

- `auth`: PostgreSQL user persistence, registration/login, BCrypt, JWT creation, and bearer-token validation.
- `product`: catalogue CRUD and product cache-aside reads.
- `inventory`: PostgreSQL stock counters, pessimistic row locking, and short-lived inventory cache-aside reads.
- `reservation`: reservation API, per-user idempotency, lifecycle transitions, and scheduled expiry.
- `common`: response envelopes, validation/error mapping, correlation IDs, and after-commit cache invalidation.
- PostgreSQL is the source of truth. Redis is best-effort and is never consulted for reservation decisions.

## Data model and migrations

Flyway runs `classpath:db/migration` at startup:

- `V1__initial_schema.sql`: users, products, inventory, reservations, foreign keys, indexes, and database checks.
- `V2__seed_dev_data.sql`: development accounts, catalogue, and initial inventory. Do not use the development profile in production.
- `V3__disable_development_accounts_outside_dev.sql`: disables exact seeded development accounts when the Flyway `seed_enabled` placeholder is not `true`. Since Flyway applies a versioned migration only once, `DevelopmentSeedAccountProfileEnforcer` also reconciles these seed rows during startup: it enables only rows matching the original seed password hashes in `dev`, and disables the seed identities otherwise.

Compose explicitly activates the `dev` profile; `application-dev.yml` enables the seeds and the local CORS origins. No development profile is implicit for a native run. `application-prod.yml` disables seeded accounts, requires `JWT_SECRET`, and has no default CORS allowlist. Database username and password must be explicitly configured in every profile. Do not edit already-applied migrations; add a new versioned migration for future schema changes. The actual history of any external database has not been inspected from this workspace.

## Local container topology

The root `docker-compose.yml` currently describes:

- PostgreSQL 16 with a named persistent data volume and `pg_isready` health check.
- Redis 7 with `redis-cli ping` health check.
- The Java 21 Spring Boot backend, started after both dependencies report healthy and checked through Actuator.

Published ports bind to loopback by default. There is no frontend source, package manager manifest, or build script in this project, so a React service and frontend image cannot yet be defined from repository evidence.

## HTTP surface

Routes and access levels are listed in the [README API overview](../README.md#api-overview). Product/inventory reads are public; mutations require ADMIN. Reservation routes require a valid JWT and operate only on the token owner's reservations. Swagger UI and OpenAPI are available at `/swagger-ui.html` and `/api-docs`.

There is no frontend client in this repository to compare against the API. Development CORS permits the conventional local origins `http://localhost:3000` and `http://localhost:5173` by default; production origins must be explicitly configured.

## Cache behavior

Product and inventory reads use cache-aside with configured TTLs. Redis read failures return a cache miss so the service reads PostgreSQL; write and eviction failures are logged and do not fail the API. Writes invalidate affected keys after the PostgreSQL transaction commits.
