# Phase 0 — Database Map (`V0001`–`V0040`)

**Schema Engine:** MySQL `8.0`, managed exclusively by Flyway (`backend/src/main/resources/db/migration/V0001` through `V0040`), validated at boot via `spring.jpa.hibernate.ddl-auto=validate` and `DatabaseSchemaMigrationTest` (`9/9` passing).

---

## 1. Migration History Summary

| Range | Domain & Schema Objects |
|---|---|
| `V0001` | Identity & Access: `users`, `roles`, `user_roles`, `refresh_tokens`, `otp_challenges`, `user_consents` |
| `V0002`, `V0010`, `V0019`, `V0023`, `V0028`, `V0029`, `V0034`, `V0035` | Stores & Serviceability: `stores`, `store_users`, `store_service_pincodes`, `delivery_zones` (spatial indexes), `brand_settings`, operating status & location confirmation |
| `V0003`, `V0004`, `V0011`, `V0017`, `V0024`–`V0026`, `V0030`, `V0037`, `V0039` | Catalogue & Inventory: `categories` (hierarchy), `products` (incl. `name_kn`, `V0039` 13 rich metadata columns), `product_variants` (default variants), `product_images`, `store_products`, `store_inventory`, `store_product_prices` (cost/competitor/provisional), `import_jobs`, `import_preview_rows` |
| `V0005`, `V0012`, `V0015`, `V0032` | Cart, Wishlist & Coupons: `carts` (guest `X-Guest-Token` support), `cart_items`, `wishlists`, `coupons` (free-delivery flag), `coupon_redemptions` |
| `V0006`–`V0008`, `V0013`, `V0014`, `V0020`, `V0027`, `V0033`, `V0036`, `V0038` | Orders, Payments, Delivery & Outbox: `addresses` (dedupe index), `orders`, `order_items`, `order_status_history`, `order_feedback`, `payments`, `refunds`, `webhook_events`, `deliveries`, `delivery_provider_priorities`, `event_outbox` |
| `V0009`, `V0016`, `V0021`, `V0022`, `V0031` | Engagement, Support & Audit: `notifications`, notification preference columns, `product_suggestions`, `support_tickets`, `support_ticket_messages`, `support_ticket_status_history`, `audit_logs` |
| `V0040` | Privileged Staff MFA: `users.mfa_enabled`, `mfa_secret_enc`, `mfa_pending_secret_enc`, `mfa_last_used_step`, `mfa_enrolled_at`; `user_mfa_recovery_codes`; `staff_mfa_challenges` |

---

## 2. Notable Schema Observations (Read-Only Findings)

1. **Duplicate Migration Naming Note (Applied — Do Not Edit):** Both `V0019__store_status_inactive.sql` and `V0023__store_status_inactive.sql` exist in `db/migration/` (already applied in sequence; must not be modified or renamed).
2. **Next Safe Migration Number:** `V0041__*.sql`.
3. **Key Integrity Patterns:** Optimistic locking (`@Version`) on `User` and transactional entities; SHA-256 hashed refresh tokens, MFA challenges, and single-use recovery codes; AES-256-GCM encrypted TOTP secrets (`users.mfa_secret_enc`).
