# Concurrency and load verification

## Automated concurrency test

`ReservationConcurrencyIT` uses Testcontainers PostgreSQL and Spring `MockMvc`; 100 worker threads submit authenticated reservation HTTP requests for a single isolated product with 10 units. It expects exactly:

- 10 `201 Created` responses and 10 persisted reservations.
- 90 `409 Conflict` responses whose error message indicates insufficient stock.
- No negative inventory counters and `total = available + reserved + sold`.

This is concurrent in-process HTTP/MVC coverage, not a network-throughput benchmark. It reports no latency or requests-per-second measurement. Redis is configured as unavailable for this integration test to exercise best-effort cache fallback; `CacheRedisFailureTest` separately injects Redis read/write/delete failures.

## Run when prerequisites are installed

From the project root in PowerShell:

```powershell
mvn -f backend\pom.xml verify
```

The test uses Testcontainers PostgreSQL and requires Docker Desktop to be running with Linux containers. Maven's `verify` lifecycle runs Surefire unit tests and the configured Failsafe integration-test/verify goals. The POM's default Failsafe patterns discover `ReservationConcurrencyIT`.

No concurrency, throughput, or API test has passed in the current workspace because Java, Maven, and Docker are unavailable. Do not treat the assertions above as measured results until the command completes successfully.

## Troubleshooting

- `Could not find a valid Docker environment`: start Docker Desktop and verify `docker version`.
- `mvn` or `java` not recognized: install Maven and a Java 21 JDK, configure `PATH` and `JAVA_HOME`, then open a fresh PowerShell window.
- Testcontainers cannot pull PostgreSQL: verify Docker network access and image-pull permissions.
- Re-run the full `verify` command after fixing an environment issue; do not infer a pass from compilation alone.
