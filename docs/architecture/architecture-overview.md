# Architecture Overview

Farmers2Customers is a modular monolith backend serving three clients over versioned REST (`/api/v1`):

- `apps/customer-web` — React storefront
- `apps/admin-web` — React admin/outlet dashboard
- `apps/mobile` — Expo React Native app

Backend (`backend`) is a Spring Boot modular monolith under `com.farmers2customers`, organized by domain (`auth`, `catalog`, `store`, `cart`, `inventory`, `order`, `payment`, `delivery`, `user`, `notification`, `support`, `suggestion`, `serviceability`, `analytics`, `common`). It owns business rules, authorization, outlet scoping, inventory, payments, and migrations.

External integrations: Razorpay (online payments), COD, delivery-provider adapters, SMS/email OTP, FCM notifications. Data stores: MySQL 8 (Flyway), Redis (cache/rate-limit/locks), object storage for images.

Authoritative detailed design: `system-architecture.md` and `ARCHITECTURE_DECISION_REGISTER.md` in this directory.
