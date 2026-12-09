# OTP / SMS Readiness

## Existing controls (verified)

- `OtpService`: 6-digit CSPRNG codes (`RANDOM` SecureRandom), 5-minute TTL,
  max 5 verify attempts, per-phone request limit (3/10min), resend cooldown,
  channel SMS|EMAIL with E.164 Indian-mobile + email validation.
- `RateLimitFilter`: otp/request 10/h/IP, otp/verify 5/m/IP, per-destination
  verify throttle — replay prevention via attempt counters + audit events
  (`OTP_VERIFY_FAILED` etc.).
- `LoggingOtpSender`: dev/test only (`!staging & !prod`), codes to
  `lastCodes` map for tests; `F2C_DEV_OTP=on` additionally logs codes —
  never enabled in deployed envs.
- `UnavailableOtpSender`: staging/prod default → honest 503, no fake OTP,
  no bypass.

## New this pass — `Msg91OtpSender`

- `backend/.../auth/service/Msg91OtpSender.java` — MSG91 Flow API v5 adapter
  for the Indian DLT transactional route.
- Active only with `f2c.sms.provider=msg91` on staging/prod profile; fails
  fast at startup if `auth-key`/`sender-id`/`dlt-template-id` missing.
- Sends OTP as the DLT template variable (`recipients[0].OTP`); mobile
  normalized to digits; 3s connect / 10s read timeouts; provider/transport
  failure → 502 `SERVICE_UNAVAILABLE` (retryable) and **never logs the code**.
- Config: `F2C_SMS_PROVIDER`, `F2C_MSG91_AUTH_KEY`, `F2C_SMS_SENDER_ID`,
  `F2C_SMS_DLT_TEMPLATE_ID`, `F2C_MSG91_BASE_URL`, `F2C_MSG91_OTP_VARIABLE`.
- Tests: `Msg91OtpSenderTest` **3/3** — request shape (template_id, sender,
  mobiles, OTP var), provider-error → ApiException without code leakage,
  missing-credential fail-fast.

## Blocker (external)

Real delivery pending: MSG91 account + DLT-registered sender ID + approved
OTP template (template must contain the OTP variable). No keys/sender IDs
invented — config placeholders only. If the business chooses a different
provider (Twilio/Textsense/etc.), the `OtpSender` interface keeps the swap
isolated to one adapter class.
