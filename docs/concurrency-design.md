# Concurrency and inventory accounting

## PostgreSQL is authoritative

Reservation decisions never use cached inventory. The inventory row is loaded with `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`) before stock changes. PostgreSQL also enforces non-negative counters and:

```text
total_quantity = available_quantity + reserved_quantity + sold_quantity
```

The service methods update the reservation and inventory inside one Spring transaction, so either both changes commit or both roll back.

## Reservation creation and idempotency

1. Lock the owning user row. This serializes reservation creation for the same user and protects the idempotency lookup across different products.
2. Look up `(user_id, idempotency_key)`. An identical product/quantity replay returns the original reservation; a key reused with a different payload returns `409`.
3. Load an active product, then lock its inventory row.
4. Reject a quantity above `available_quantity` with `409`; otherwise move units from available to reserved and persist a pending reservation before commit.

The unique database constraint on `(user_id, idempotency_key)` is a final guard in addition to the user-row lock.

## Lifecycle and lock ordering

- Confirmation locks the reservation row, verifies it is pending and unexpired, then locks inventory; units move from reserved to sold.
- Cancellation locks the reservation row, verifies it is pending, then locks inventory; units move from reserved back to available.
- Expired reservations are selected in bounded batches using PostgreSQL `FOR UPDATE SKIP LOCKED`, then inventory is locked and units are released in the same transaction.
- A confirmation racing cancellation or expiry serializes on the reservation row; only one transition from `PENDING` can succeed. An expired confirmation releases stock and records `EXPIRED`.
- Mutating code follows reservation/user then inventory ordering; creation's user lock is independent of existing reservation rows. Cache invalidation is registered after commit.

The per-user creation lock is deliberately conservative and can limit parallel writes for one account. It is not a substitute for the product inventory lock, which protects contention across distinct users.

## Verification scenario

`ReservationConcurrencyIT` is written to issue 100 concurrent authenticated HTTP requests for one isolated product with 10 available units. It asserts exactly 10 `201` results, 90 insufficient-stock `409` results, 10 persisted reservations, non-negative counts, and the inventory equality above. The test has not been run in the current environment; no outcome is claimed.
