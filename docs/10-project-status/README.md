# 10 — Project Status

## Implementation Status
- **Implemented**: Core hyperlocal marketplace (OTP + password auth, mandatory privileged staff MFA, outlet discovery & delivery zones, outlet-scoped catalogue/pricing/rich product metadata/inventory/reservations, COD + Razorpay checkout/refunds, admin RBAC + audit logs, MCP server with human-approval tokens, customer-web, admin-web, mobile Expo app, Flyway `V0001–V0040`).
- **Partially Implemented / Profile-Gated**: External OTP (MSG91), Email (SES), and Delivery adapters (`SHIPROCKET_QUICK`) are implemented and gated by properties/profiles; dev defaults use logging/mock adapters.
- **Prepared Only (Not Deployed)**: Hostinger VPS Docker Compose stack (`docker-compose.vps.yml`, `infrastructure/nginx/hostinger-vps.conf`, `infrastructure/scripts/`, `.github/workflows/deploy-vps.yml`); legacy AWS Terraform definitions are archived under `infrastructure/archive/aws-terraform/`.

## Deployment Readiness Notes
1. Hostinger VPS deployment configuration is prepared and offline-validated, but no VPS has been provisioned or deployed yet.
2. Live Razorpay, MSG91, SES, Shiprocket Quick, and VPS SSH/TLS secrets must be configured in the target VPS `.env` / GitHub environment secrets before production launch.
3. Mobile cold-launch and warm-resume behavior should be verified on a physical Android device/emulator (Expo export alone does not verify device runtime).
