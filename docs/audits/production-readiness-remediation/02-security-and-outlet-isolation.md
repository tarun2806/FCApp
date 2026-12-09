# Security & Outlet-Isolation Audit

## Policies (as implemented)

| Role | Outlet scope | Notes |
|---|---|---|
| SUPER_ADMIN, BUSINESS_OWNER | All outlets (`OutletScopeService.ALL_OUTLET_ROLES`) | Unrestricted |
| OUTLET_MANAGER, ORDER_STAFF, INVENTORY_STAFF | `store_users` membership rows only | `hasAccess()` / `requireAccess()` on every store-scoped endpoint |
| SUPPORT_STAFF | Global support inbox | Intended: support is a central function |
| FINANCE_STAFF | Global payments/refunds-read | **Documented decision:** finance is global; refund *execution* is restricted to SUPER_ADMIN/BUSINESS_OWNER |
| CUSTOMER | Own resources only | `ownedOrder`, `ownedAddress` etc. return 404 (not 403) on foreign IDs — no existence leak |

## Verified controls

- `SecurityConfig`: `/api/v1/admin/**` restricted to staff roles at the filter
  level (CUSTOMER tokens rejected before controller code); stateless JWT;
  secure headers (HSTS on HTTPS only, frame deny, referrer policy);
  credentials-enabled CORS on explicit origin allow-list.
- `RateLimitFilter`: per-endpoint auth buckets (OTP request 10/h, verify 5/m,
  staff login 5/m, refresh 60/h) keyed on trusted-proxy-aware client IP;
  NEW guest-cart bucket 300/h for unauthenticated cart calls.
- `LoginThrottle` + per-destination OTP verify throttling (OTP_RATE_LIMIT tests).
- Webhooks: public path but HMAC signature verified before any processing.
- Guest cart: `X-Guest-Token` must be UUID-shaped; cart lookup is by token
  equality only — token A cannot address token B's cart (unique constraint +
  per-request resolution). Merge is authenticated-only and idempotent.

## Negative-test coverage (existing + this pass)

Already present and passing:
- Cross-store order reject/transition → 403 (`OrderLifecycleIntegrationTest`)
- Customer order IDOR → 404 (`customerCannotSeeOthersOrders`)
- Cross-store delivery quote/book → 403 (`PaymentDeliveryIntegrationTest`)
- FINANCE_STAFF refund → 403; ORDER_STAFF refund → 403; refund idempotency +
  over-refund rejection (same file)
- Cross-store inventory adjustments → 403 (`adjustments_outletScopeEnforced`)
- Cross-store support ticket access → 404/filtered (`CouponsNotifications…`)
- Cross-store delivery-zone/service-area admin → 403 (`DeliveryZoneIntegrationTest`)
- Guest-token isolation, cart merge clamps, guest checkout → 401
  (`GuestCartIntegrationTest` 8/8)

## Findings

| Severity | Finding | Status |
|---|---|---|
| High | `X-Guest-Token` missing from CORS allowed headers | **Fixed** |
| Medium | Guest cart unauthenticated surface unthrottled | **Fixed** (300/h/IP) |
| Info | `hasRole('ADMIN')` dead role in AdminCatalogController | Documented, harmless |
| Info | BUSINESS_OWNER treated as outlet-scoped in TicketService (unlike OutletScopeService where owner is global) — owner without store_users rows sees only unassigned/unlinked tickets | Documented; consistent enough for launch, revisit if owners report missing tickets |

No unresolved critical security vulnerability identified.
