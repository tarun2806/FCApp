# Address Deduplication Report

## Reconciliation

`f99ed93` existed only locally on `fix/duplicate-addresses` (based on
`1bbb7bc`). Merged into this branch via `21fc094` — disjoint file sets, clean
merge. V0033 (`idx_addresses_user_pincode`) now present.

## Behavior (implemented previously, re-verified)

- `AddressService.create`: normalized-text dedup (trim/lowercase/punctuation/
  whitespace + pincode digits); match = same pincode AND (identical text key
  with coords ≤~250m when both present, OR identical line1/line2/area ≤~50m).
  Coordinates assist, never sole condition; same-locality different addresses
  preserved.
- Concurrency: `UserRepository.findByIdForUpdate` (SELECT … FOR UPDATE)
  serializes creates per customer — 4-thread test → 1 row.
- `matchedExisting:true` in `AddressResponse`; update-into-existing → 409;
  soft-delete + `CartRepository.reassignAddress`; order `address_snapshot`
  JSON untouched (history immutable).
- Admin cleanup: `POST /api/v1/admin/users/{id}/addresses/dedupe?dryRun=`
  (SUPER_ADMIN), dry-run default, audit-logged, soft-delete only.
- Live dev-DB cleanup already executed for affected user (32/33 soft-deleted,
  cart 46 → 31).

## Tests

`AddressDedupIntegrationTest` — **10/10**: dup resubmit, formatting variants,
same-locality distinct, coord veto/assist, concurrent create, update-conflict,
delete+cart re-point, ownership 404s, admin dedupe perms/dry-run/execute.
`CustomerDiscoveryCatalogIntegrationTest` — **12/12** (updated for new
contract). customer-web `addresses.test.js` — dedupeAddresses unit tests.

## Remaining

Production rollout: run dedupe endpoint per affected userId (dry-run first)
after deploy. No destructive cleanup performed anywhere.
