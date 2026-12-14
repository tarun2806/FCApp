# 09 — Operations

## Local Development Startup
1. Start local MySQL & Redis: `npm run infra:up`
2. Configure `.env` from `.env.example`
3. Start backend (`:8082`): `npm run dev:backend` (uses `scripts/dev-backend.sh`)
4. Start customer web (`:5173`): `npm run dev:customer`
5. Start admin web (`:5174`): `npm run dev:admin`

## Operational Scripts (`scripts/`)
- `scripts/dev-backend.sh`: Launches Spring Boot `dev` profile on `:8082`.
- `scripts/e2e.sh`: Provisions disposable `f2c_e2e` schema, starts ephemeral backend/preview servers, runs Playwright, drops `f2c_e2e`.
- `scripts/split-and-upload-product-images.mjs`: Splits 2×2 product grid images via `ffmpeg` and uploads to admin API.

## Health & Monitoring
- Spring Boot Actuator exposes `/actuator/health` (checked by `backend/Dockerfile` `HEALTHCHECK`).
- Required production external configs: RS256 JWT keypair (`F2C_JWT_PRIVATE_KEY` / `F2C_JWT_PUBLIC_KEY`), Razorpay live keys & webhook secret, MSG91 OTP key, AWS SES, S3 bucket, Redis, and MySQL 8.0.

## Automation programme
- [Automation registry and implementation status](./automation-registry.md)
- [n8n integration contract and security boundary](./n8n-integration-contract.md)

Spring Boot remains the source of truth for business state and transactional decisions. n8n is for external orchestration, communications, reports, and approval routing; it must not connect to or write directly to the F2C database.
