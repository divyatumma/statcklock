# Security

## Authentication and authorization

- Registration accepts username, email, and password and always assigns role `USER`; clients cannot choose their role.
- Passwords are stored with BCrypt. Login returns a signed JWT and token lifetime in milliseconds.
- API requests use `Authorization: Bearer <token>`. JWT subjects are reloaded from PostgreSQL, so disabled accounts are not authenticated and the current database role is used for authorization.
- Product creation/update and inventory adjustment require ADMIN. Reservation operations require authentication and are scoped to the authenticated user; an owner mismatch is forbidden.
- Public endpoints are product/inventory reads, authentication routes, API docs, Swagger UI, and Actuator health.

## Secrets and profiles

- The repository's `.env.example` contains non-secret local defaults and invalid credential/secret placeholders. Copy it to the ignored `.env`, replace the database password and JWT secret with local-only values, and never commit `.env`.
- `JWT_SECRET` must contain at least 32 random bytes for HS256. The development profile has a local-only fallback key; the `prod` profile requires `JWT_SECRET` to be set explicitly.
- V2 contains seeded development credentials. Activate the `dev` profile only for local development; it is not the implicit profile. Because V3 is a one-time migration whose placeholder is evaluated only when it first runs, startup profile enforcement also enables the exact seed rows in `dev` and disables their identities in every other profile. This keeps a database safe when reused after V3 has already run.
- Database credentials have no application defaults. Set `DB_USERNAME` and `DB_PASSWORD` explicitly; Compose requires `DB_PASSWORD`, and the `.env.example` JWT placeholder is deliberately too short to start the application.
- PostgreSQL and Redis Compose ports are bound to `127.0.0.1`. Redis has no password in the local-only Compose topology; do not expose it to untrusted networks.
- In the `prod` profile, `CORS_ALLOWED_ORIGINS` should be an explicit comma-separated allowlist. No wildcard origins or cookie credentials are enabled.

## CORS and browser clients

Development allows `http://localhost:3000` and `http://localhost:5173` for common React development servers. Allowed headers include `Authorization`, `Content-Type`, `Idempotency-Key`, and `X-Correlation-Id`; the correlation ID response header is exposed. There is no React frontend in this repository, so no concrete browser API client or frontend base URL can be verified.

## Limitations

The current API has no refresh-token, logout/revocation, password-reset, or rate-limiting endpoints. JWTs remain valid until expiry unless the account is disabled or the signing key changes. The development seed data is not production identity provisioning.
