# API observability — 2026-12-02

## What exists (verified)

- Backend: `[requestId=…]` in every log line; `GlobalExceptionHandler`
  (`@RestControllerAdvice`) → consistent `ApiError{status,code,message,
  details}` JSON; no stack traces in responses.
- Actuator: `/actuator/health`, `/actuator/metrics` exposed.
- Frontend: `ApiError` contract uniform; `connectivity.js` probes surface
  OFFLINE vs server errors; ConnectivityBanner shows last-synced.
- Login throttle + OTP rate limits return 429 `RATE_LIMITED`.

## Gaps

- **P3 — request ID not propagated to clients**: backend generates
  `requestId` for logs but does not return it in a response header
  (`X-Request-Id`/`X-Correlation-ID`). Adding it would let support correlate
  a UI error screenshot to backend logs.
- **P3 — no distributed tracing** (no Micrometer tracing/OTel) — acceptable
  at current scale; requestId+logs suffice.
- Validation errors: `details` payload included — verified shape via
  GlobalExceptionHandler; E2E negative tests assert error codes.
- Payment provider errors: Razorpay verify path returns structured errors;
  no sensitive data leaked (amounts/order ids only).

## Sensitive-data check

- No secrets/OTPs in responses; OTP only in dev-log when `F2C_DEV_OTP=on`
  (never in prod profile).
- Passwords bcrypt; tokens httpOnly/memory-only (verified by security.spec).
