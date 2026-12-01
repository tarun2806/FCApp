# Dependency Map

High-level dependencies after restructuring:

```text
customer-web ─┐
admin-web    ─┼─> backend REST /api/v1 ─> MySQL 8 (Flyway), Redis
mobile       ─┘        │
                       ├─> Razorpay (payments/webhooks)
                       ├─> delivery provider adapters/webhooks
                       ├─> SMS/email OTP providers
                       └─> FCM notifications
```

- Web apps are independent Vite builds; no shared runtime package.
- Mobile is an Expo app; Razorpay needs a native dev/prod build.
- Backend is the only writer of business rules, stock, payments, and authorization.
- Local/E2E ports used previously: backend `:8080`/`:18081`/`:18082`, customer preview `:5199`, admin preview `:4174`/`:4173`; confirm current env before running E2E.
- Detailed deployment/network design: `system-architecture.md`.
