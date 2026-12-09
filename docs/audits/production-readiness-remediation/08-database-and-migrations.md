# Database & Flyway Migration Report

## Chain

33 migrations `V0001`–`V0033`, strictly additive. Latest:
- `V0032__guest_carts.sql` — nullable `carts.user_id`, `guest_token` unique
- `V0033__address_dedupe_index.sql` — `idx_addresses_user_pincode`

## Validation performed

- **Fresh DB**: every Testcontainers run applies all 33 migrations cleanly
  (`Successfully applied 33 migrations … v0033`) — exercised dozens of times
  this session across the suite.
- **Dev DB (:3308)**: V0032 + V0033 applied live earlier; backend boots clean.
- **E2E disposable schema**: `f2c_e2e` created + migrated by `scripts/e2e.sh`
  on each run (in progress at time of writing).
- `DatabaseSchemaMigrationTest` asserts migration count = 33, table set,
  reference data (8 roles, 3 stores, 18 categories, 4 inactive providers).

## Notes / anomalies (documented, not "fixed")

- `V0019` and `V0023` are identical `store_status_inactive` migrations —
  redundant but sequentially safe; already applied → left untouched per
  "never modify an applied migration".
- Pre-existing dev-data drift found earlier (unrelated): a `users.status`
  value outside the enum caused a 500 on one staff login; row corrected to
  ACTIVE. Recommend a data-integrity sweep before prod import.
- MySQL temporal contract: `datetime(6)` columns store micros, round-half-up.
  `expectedReopenAt` input is now normalized at the API boundary (FIX-04).
  Other Instant-accepting endpoints should be reviewed for the same contract
  if sub-second precision matters.

## Safety rules honored

No applied migration modified; no Flyway repair; no data deleted; V0033 is a
non-unique index (safe online DDL on InnoDB for this table size).
