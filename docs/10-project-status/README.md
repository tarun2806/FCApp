# 10 — Project Status

## Implementation Status
- **Implemented**: Core hyperlocal marketplace (OTP + password auth, outlet discovery & delivery zones, outlet-scoped catalogue/pricing/inventory/reservations, COD + Razorpay checkout/refunds, admin RBAC + audit logs, customer-web, admin-web, mobile Expo app, Flyway `V0001–V0039`).
- **Partially Implemented / Profile-Gated**: External OTP (MSG91), Email (SES), and Delivery adapters (`SHIPROCKET_QUICK`) are implemented and gated by properties/profiles; dev defaults use logging/mock adapters.
- **Defined Only (Not Deployed)**: AWS Terraform stack (`infrastructure/terraform/`) and production SPA hosting/CD pipelines.

## Production Readiness Gaps
1. Terraform AWS infrastructure has not been applied; no production `.tfstate` or CD deployment workflow exists.
2. Live Razorpay, MSG91, SES, and Shiprocket Quick credentials must be provisioned in Secrets Manager before production launch.
3. Mobile cold-launch and warm-resume behavior should be verified on a physical Android device/emulator (Expo export alone does not verify device runtime).
4. `customer_app_domain` / `admin_app_domain` variables in `infrastructure/terraform/variables.tf` do not yet have corresponding S3/CloudFront SPA hosting resources in `main.tf`.
