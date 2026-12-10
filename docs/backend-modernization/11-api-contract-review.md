# 11 — API Contract & Versioning Review

## Inventory

32 controllers, ~190 mappings under `/api/v1`. Prefix convention consistent:
`/auth`, `/cart`, `/catalog` (public), `/admin/*`, `/orders`, `/checkout`,
`/payments`, `/webhooks/*`, `/geo/*`, `/delivery*`, `/serviceability`,
`/notifications`, `/support`, `/suggestions`, `/feedback`, `/addresses`,
`/users`, `/analytics`, `/audit`, `/environment`, `/brand`, `/banners`,
`/categories`, `/store-discovery`, `/uploads/products/**` (static).

## Conventions verified

- Uniform error contract `ErrorResponse{code,message,...}` via
  `ApiException`/`ErrorCode` + `GlobalExceptionHandler`. PASS.
- Pagination: Spring `Pageable` + `max-page-size` cap. PASS.
- Idempotency: `Idempotency-Key` required on checkout place + refund initiate;
  replay returns winner's resource. PASS.
- Versioning: single `/api/v1` prefix; no v2 — consistent. Deprecation policy
  undocumented but no deprecated routes detected.
- Webhooks are the only unsigned-by-JWT surface — signature-verified instead.

## Gaps

- **A1:** No OpenAPI/Springdoc dependency — API docs are code-only. For a
  public-ish API consumed by 3 first-party clients this is acceptable; adding
  springdoc is optional, low priority.
- **A2:** Route duplication is a *client* concern (customer-web aliases), not
  backend — backend routes are canonical.
- **A3:** `ErrorCode` enum coverage of all failure modes should be audited
  against controller throw sites during implementation (spot-check).
- **A4:** Unused endpoints: none confirmed dead; `ProbeController` exists in
  **test** sources only (fine).
- Contract preservation: no route renames/removals proposed anywhere in this
  audit — PASS by design.
