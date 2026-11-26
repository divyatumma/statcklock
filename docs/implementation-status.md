# StockLock runtime verification status

## 1. Verified and passed

- Java 21.0.13.1 (Temurin), Maven 4.0.0-rc-7, and Docker Desktop 4.99.0/Docker Engine 29.9.3 were verified. The current PowerShell session needs explicit Java/Maven/Docker paths; no persistent PATH or system settings were changed.
- Full verification passed with `BUILD SUCCESS` using the exact Maven command shown below. Surefire: 7 tests, 0 failures, 0 errors, 0 skipped. Failsafe: 7 tests, 0 failures, 0 errors, 0 skipped.
- `ReservationConcurrencyIT.concurrentRequestsNeverReserveMoreThanAvailableStock` passed: 100 simultaneous authenticated requests against 10 units resulted in exactly 10 HTTP 201 successes and 90 HTTP 409 insufficient-stock responses. Final inventory assertions passed: available 0, reserved 10, sold 0, total 10, with exactly 10 reservation records.
- The clean PostgreSQL 16 Testcontainers database validated and applied all 3 Flyway migrations through V3. The test database was disposable; no Compose PostgreSQL volume or existing database was used.
- Integration coverage passed for sequential idempotency/replay and key mismatch, confirmation, cancellation, expiration, authorization/ownership, disabled-user JWT rejection, registration/login, CORS, and PostgreSQL fallback when Redis is unavailable.
- Redis DTO JSON serialization round-trip passed for product and inventory records, including `Instant`.
- Docker Compose syntax validation passed using `.env.example`; no Compose services were started. The project-specific StockLock Docker volume name was not present in the Docker volume listing; no volumes were altered.
- No local `.env` was created or read. `backend\mvnw.cmd` and the `frontend\` directory are absent.

## 2. Verified and failed

- Earlier attempts exposed and fixed these verified defects:
  - `SecurityConfig` used the wrong `DaoAuthenticationProvider` constructor for Spring Security 6.3; it now sets the `UserDetailsService` explicitly.
  - `DevelopmentSeedAccountProfileEnforcerTest` called a nonexistent `MockEnvironment.withActiveProfiles`; it now uses `setActiveProfiles`.
  - Full application startup had no `RedisTemplate<String,Object>` bean; a configured template with string keys and Jackson JSON values is now provided.
  - Redis JSON serialization lacked Java time support; the configured serializer now uses Boot's module-configured `ObjectMapper`, and the focused round-trip test covers `Instant`.
  - Reservation integration test cleanup called a derived delete query without a transaction; `ReservationRepository.deleteByProductId` is now transactional.
  - Docker Engine 29 rejects the older API version selected by Testcontainers 1.20.3. Failsafe now sets API version 1.44; the full test lifecycle passed with that project setting.
- A prior full run failed before tests because Windows Testcontainers could not discover the then-WSL-only Docker endpoint. Docker Desktop was subsequently installed and verified on Windows; the final run used it successfully.
- `docker compose config` without an env file correctly rejected missing required `DB_PASSWORD`; using `.env.example` for read-only validation passed. No `.env` was created.
- Maven emitted effective-model warnings and Flyway metadata endpoint warnings (DNS failure for `nexus.flywaydb.org`, HTTP 401 for its GitHub Packages endpoint). Required dependencies resolved from Maven Central; final compilation and tests passed.

## 3. Not run because of missing prerequisites

- Docker image build, Compose service startup/health/log checks, external HTTP API checks, and actuator health checks were not run. Compose configuration validation was read-only; no Compose service was started.
- Flyway compatibility against a representative pre-existing database was not run. V2 has a previously identified seed conflict risk on some baselined/non-empty schemas; only a clean ephemeral PostgreSQL database was tested.
- Maven 3.9.x was not tested; available Maven was 4.0.0-rc-7. The successful Maven RC run is not proof of Maven 3.9.x parity.
- No frontend build or browser/API compatibility check is possible: the repository has no `frontend\` directory, `package.json`, package lockfile, app source, `index.html`, or Vite/Webpack/Next configuration.
- Dedicated persistence-failure rollback and confirm-after-expiration test cases are not present; these cases were not separately verified.
- No machine/user environment settings or PostgreSQL volumes were changed.

## 4. Static checks only

- Read the README and requested architecture, concurrency, security, load-testing, status, POM, Compose, and environment-example files, then reviewed the current Java source, tests, and V1–V3 migration scripts.
- Parsed `backend\pom.xml` as XML: Spring Boot 3.3.5, Java 21, JJWT 0.12.6, Springdoc 2.6.0, and Testcontainers 1.20.3 are declared. Maven 4.0.0-rc-7 resolved dependencies and passed full verify; Failsafe pins Docker API 1.44 because Docker Engine 29 rejects Testcontainers' older default.
- The POM configures Surefire with its default `*Test` discovery and Failsafe with `integration-test` and `verify`; default Failsafe patterns include `*IT`, matching `ReservationConcurrencyIT`. The integration test no longer skips when Docker is absent.
- Static source inspection found and fixed missing `UserDetails` methods on `AuthenticatedUser`. Disabled-user JWT rejection passed its integration test; seed-account profile enforcement and guarded inventory reset passed their unit tests. Required database credentials were used by the clean Testcontainers context. These tested paths compiled and ran as part of the final verification.
- Reviewed reservation transaction and locking code: reservation creation locks a user row for idempotency, then locks inventory; lifecycle operations lock the reservation then inventory; PostgreSQL checks prohibit negative inventory and enforce `total = available + reserved + sold`; the unique `(user_id, idempotency_key)` constraint provides a database backstop. The clean-database concurrent integration test passed and exercised the 10/90 outcome.
- Reviewed migration order and seed data. V1 defines the schema/constraints; V2 inserts two seed users and eight products/inventory rows; V3 conditionally disables exact seed rows based on the Flyway placeholder. Migrations were not changed. The new startup profile enforcer addresses the fact a Flyway versioned migration will not rerun after switching profiles.
- Static migration risk: V2 only ignores conflicts on username/SKU/product ID. An existing account with a seed email but a different username can make V2 fail. With `baseline-on-migrate: true`, pre-existing non-seed products can also make V2's inventory seed `CASE` produce null quantities. Existing schema/history was unavailable; do not point this setup at a non-empty database without inspecting its Flyway history and schema.
- Compared Compose settings with Spring configuration and Dockerfile: DB name/user/password, backend port, Redis host/port, JWT, CORS, reservation settings, and cache TTLs align; optional values use application defaults. Compose health-gates backend startup on PostgreSQL and Redis and publishes ports on loopback. `docker compose --env-file .env.example config --quiet` passed; `docker compose config` without an env file failed because required `DB_PASSWORD` was unset.
- Static POM/YAML/import checks passed: POM XML and Failsafe goal assertions; PyYAML syntax parsing for Compose, CI, and all Spring profile YAML; Compose service/health/host-reference assertions; project-internal imports resolve across 52 Java files; V2/V3/runtime seed fingerprints match; reset visibility, required Docker test setting, and frontend absence assertions pass. POM XML and the five Compose/CI/Spring YAML files were parsed again after documentation edits. Compose configuration was additionally validated by Docker Compose with `.env.example`, without starting services.
- README API documentation is derived from controller/DTO source and explicitly marked runtime-unverified. It covers methods, access, body fields/validation, response DTOs, and common status codes. Framework-level malformed JSON, missing headers, and path conversion errors do not all have explicit `ApiResponse` handlers.

## 5. Remaining known risks

- **High / verified scope:** The no-oversell guarantee passed the existing 100-request/10-stock PostgreSQL test. This is evidence for that scenario, not a proof of all possible concurrency schedules or failures.
- **High / migration compatibility:** V2 can fail on some pre-existing/baselined schemas as described above. No existing database was inspected or modified; evaluate representative data only in a separate disposable database.
- **Medium / test coverage:** The current idempotency regression is sequential, not concurrent. The suite does not explicitly assert rollback after a reservation persistence failure or confirming an already-expired pending reservation. Source behavior appears transactional, but these cases are not verified.
- **Medium / API readiness:** Product listing accepts a caller-supplied page size without an explicit upper bound. Some malformed HTTP binding errors may not use the documented `ApiResponse` envelope. Product detail-by-ID can return inactive products although catalogue listing filters them.
- **Frontend remains absent:** No client code or package configuration was present to validate endpoint usage. Development CORS allows the common localhost origins only.
- Docker image/Compose stack and CI workflow remain unbuilt/unexecuted.

## 6. Exact commands to reproduce results

Java 21, Maven 4.0.0-rc-7, and Docker Desktop are installed. This session does not resolve them on `PATH`; PowerShell can use explicit paths without changing settings:

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
$env:PATH = "$env:JAVA_HOME\bin;C:\Users\divya\AppData\Local\Programs\DockerDesktop\resources\bin;$env:PATH"
& "$env:JAVA_HOME\bin\java.exe" --version
& "C:\apache-maven-4.0.0-rc-7-bin\apache-maven-4.0.0-rc-7\bin\mvn.cmd" -version
& "C:\Users\divya\AppData\Local\Programs\DockerDesktop\resources\bin\docker.exe" version
& "C:\Users\divya\AppData\Local\Programs\DockerDesktop\resources\bin\docker.exe" compose version
```

The source-only POM/YAML syntax checks can be repeated if Python and PyYAML are already installed:

```powershell
python -c "import xml.etree.ElementTree as E; E.parse(r'backend\pom.xml'); print('POM XML OK')"
python -c "import yaml; from pathlib import Path; f=[r'docker-compose.yml',r'.github\workflows\ci.yml',r'backend\src\main\resources\application.yml',r'backend\src\main\resources\application-dev.yml',r'backend\src\main\resources\application-prod.yml']; [yaml.safe_load(Path(x).read_text(encoding='utf-8')) for x in f]; print('YAML syntax OK')"
```

Full verification passed with this command. Testcontainers creates its own ephemeral PostgreSQL container and does not use the Compose PostgreSQL volume:

```powershell
& "C:\apache-maven-4.0.0-rc-7-bin\apache-maven-4.0.0-rc-7\bin\mvn.cmd" -f backend\pom.xml verify
```

For Compose validation, preserve any existing local `.env` rather than overwriting it:

```powershell
if (-not (Test-Path '.env')) { Copy-Item .env.example .env } else { Write-Output '.env exists; preserve it and edit only if needed' }
notepad .env
docker compose config
```

Replace the sample DB password and short JWT placeholder with local-only values; the JWT key must contain at least 32 random bytes. Before `docker compose up`, inspect `docker volume ls` and the Compose project's exact volume name. Then substitute that name below. The read-only mount checks whether the PostgreSQL data directory has been initialized; it does not inspect application rows, so if the volume is initialized or its contents remain uncertain, do not start Compose against it.

```powershell
$volume = 'replace-with-exact-compose-volume-name'
docker volume inspect $volume
docker run --rm --mount "type=volume,source=$volume,target=/data,readonly" postgres:16-alpine sh -c "if [ -f /data/PG_VERSION ]; then echo initialized; cat /data/PG_VERSION; else echo empty; fi"
```

Only after confirming the volume is a safe local target:

```powershell
docker compose up --build -d
docker compose ps
docker compose logs --follow backend
Invoke-RestMethod http://localhost:8080/actuator/health
docker compose down
```

`docker compose down` preserves the PostgreSQL volume. Never use `docker compose down --volumes`. The full Maven test lifecycle and clean-database migrations passed; Compose services and the separate representative existing-database migration check remain unrun.
