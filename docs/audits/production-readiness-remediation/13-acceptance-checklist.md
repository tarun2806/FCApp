# Production Acceptance Checklist

- [x] Correct branch history preserved — `chore/production-readiness-remediation` from `origin/feat/order-management`; address dedup merged (`21fc094`), nothing lost
- [x] Address deduplication reconciled — V0033 + service/controller/tests merged; 10/10 + 12/12 tests
- [x] Guest shopping secure — token isolation, CORS fix, rate limit added
- [x] Guest cart merge verified — adopt/sum-clamp/idempotent (9/9 incl. concurrent first-writes)
- [x] Order workflow consistent — transition table enforced
- [x] Rejection and cancellation audited — **fixed this pass** (reject + customer cancel)
- [x] Cross-outlet authorization verified — existing negative suite + policies documented
- [x] Payment workflow tested — signature/dedup/idempotency verified; live creds blocked
- [ ] OTP provider integrated — **adapter done + tested; live delivery blocked on DLT/MSG91 credentials**
- [x] Catalogue and stock integrity verified — checkout guards, ledger, seeder scoped to dev
- [x] Flyway migrations validated — 33 apply cleanly on fresh DB every run
- [x] Customer web tests pass — 72/72
- [x] Admin web tests pass — 41/41
- [x] Backend tests pass — full suite **182/182**; cart/order-touching classes re-run on final code: GuestCart 9/9, CartMigration 12/12, OrderLifecycle 9/9, RefreshCheckoutConcurrency 4/4, Concurrency 3/3, PaymentDelivery 6/6, Coupons 6/6, AddressDedup 10/10, OtpRateLimit 2/2, OutletOperatingStatus 6/6
- [x] Mobile tests pass — 11/11; Android export succeeds
- [x] Playwright E2E passes — customer-web **31/31** + admin-web **7/7** on final code (earlier admin login flake did not recur; guest-cart 500 fixed)
- [x] Production builds pass — both vite builds ✓
- [x] Deployment plan verified — terraform validate ✓; apply blocked on approval
- [x] No unresolved critical security vulnerability — CORS + rate-limit gaps fixed

## External blockers (need business action)

1. MSG91/DLT credentials for live OTP (`F2C_MSG91_AUTH_KEY`, sender-id, template-id)
2. Razorpay live keys + webhook secret (`F2C_RAZORPAY_*`)
3. AWS approval for `terraform apply` + secrets population
4. Physical device testing for mobile
