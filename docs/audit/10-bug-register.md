# 10 — Bug Register

| ID | Sev | Description | Evidence | Root cause | Fix | Status |
|---|---|---|---|---|---|---|
| BUG-01 | **Critical** | Fresh DB migration fails: `V0010` SQL syntax error near `'s operations'` | `mvn test` → FlywaySqlScriptException; all integration tests error | Unescaped apostrophe in `'outlet's operations'` | Escaped to `''` | FIXED — verified |
| BUG-02 | **Critical** | `V0014` fails: `Duplicate column name 'priority'` (+ refunds cols) | Same test run | Reconstructed V0007/V0008 already contain those columns; V0014 ALTERs redundant | Removed ALTERs, kept OWN_FLEET seed | FIXED — verified |
| BUG-03 | **Critical** | `V0022` would fail: `users.notify_*` already in V0001 | Column diff live-vs-migrations | Same reconstruction duplication | Reduced to documented no-op | FIXED — verified |
| BUG-04 | **Critical** | Missing columns vs entities: `carts.address_id`, `orders.customer_note`, `order_items.fulfilment_status`, `order_items.packed_quantity` → Hibernate `validate` fails | Schema diff (live DB vs migration-built scratch DB) | Stub migrations V0012/V0013 lost their ALTERs in restore | Re-added ALTERs to stubs | FIXED — verified |
| BUG-05 | **Critical** | Missing seed data: 3 stores, 5 categories, 3 delivery providers absent from migrations | `referenceDataSeeded` test; live DB dump | Seed INSERTs lost in restore | Re-seeded in V0010 from live DB values | FIXED — verified |
| BUG-06 | High | Render-phase `navigate()` in `LoginPage` (React warning / potential loop) | `LoginPage.jsx:25` | navigate called during render | Moved to `useEffect`; render returns null | FIXED — build+tests green |
| BUG-07 | High | Outlet scope bypass on admin order/delivery endpoints | Code review vs ROLE_PERMISSION_MATRIX §3 | `OutletScopeService` unused in AdminOrder/AdminDelivery controllers | `requireOutletAccess` on all store-scoped endpoints | FIXED — compiles; needs integration test (see 11) |
| BUG-08 | Medium | Stale test expectations (20 migrations, 3 coord-less stores) | Test failures after fixes | Tests predated V0021/V0022 and coord updates | Updated to 22 / 1 | FIXED |
| BUG-09 | Medium | Edited applied migrations change Flyway checksums → existing DBs need `flyway repair` | Flyway validate on dev DB | Files reconstructed post-restore | **ACTION REQUIRED**: run `mvn flyway:repair` (or equivalent) against dev/staging DBs before next boot | OPEN — operator action |
| BUG-10 | Low | admin-web had no `.env.local` → defaulted API to :8080 (foreign container) | CORS errors in browser | Missing env file | Created `.env.local` → :8082 | FIXED (local, gitignored) |
