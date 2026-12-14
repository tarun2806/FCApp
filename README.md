# Farmers2Customers (F2C / FCApp)

Hyperlocal farm-to-doorstep fresh produce and grocery platform with outlet-scoped catalogue, pricing, inventory, delivery-zone serviceability, and order fulfilment.

## Business Purpose & Features
- **Outlet-Scoped Storefront**: Customers set their delivery location (GPS, search, or map pin), match to the nearest active outlet serving their zone, and shop outlet-specific stock and prices.
- **Guest & Authenticated Shopping**: Guest cart (`X-Guest-Token`) seamlessly migrates on phone OTP sign-in; supports COD and Razorpay online payments.
- **Operations Admin Portal**: Role-based outlet operations for orders, inventory, outlet pricing, delivery zones/dispatch, CSV imports, coupons, support, audit logs, and reports.
- **Mobile App**: Expo / React Native app sharing the same REST API.

## System Architecture
- **Customer Web**: React 19, Vite 6, React Router 7, Tailwind CSS 4, Motion, MapLibre GL (`apps/customer-web/`)
- **Admin Web**: React 19, Vite 6, React Router 7, Tailwind CSS 4, Motion, MapLibre GL / Leaflet (`apps/admin-web/`)
- **Mobile**: Expo ~58.1.0, React Native 0.88.1, React Navigation 7 (`apps/mobile/`)
- **Backend**: Java 21, Spring Boot 4.1.3, Spring Security (RS256 JWT + `HttpOnly` refresh cookie), JPA/Hibernate, Flyway `V0001–V0040` (`backend/`)
- **Data & Infra**: MySQL 8.0, optional Redis 7 (`docker-compose.yml` for local dev), Hostinger VPS target deployment (`docker-compose.vps.yml` + `infrastructure/nginx/hostinger-vps.conf` — prepared for future deployment; legacy AWS Terraform archived in `infrastructure/archive/aws-terraform/`).

## Quick Start (Local Dev)
```bash
cp .env.example .env
npm run infra:up        # Starts MySQL (:3308) and Redis (:6379)
npm run dev:backend     # Spring Boot API on :8082
npm run dev:customer    # Customer Web on :5173
npm run dev:admin       # Admin Web on :5174
```

## Testing & Verification
```bash
cd backend && mvn test                                              # Backend unit + Testcontainers MySQL
npm test --workspace apps/customer-web -- --run                     # Customer Web unit tests
npm run build --workspace apps/customer-web                         # Customer Web production build
npm test --workspace apps/admin-web -- --run                        # Admin Web unit tests
npm run build --workspace apps/admin-web                            # Admin Web production build
npm test --workspace apps/mobile && npm run export:android --workspace apps/mobile
npm run test:e2e                                                    # Full Playwright E2E (scripts/e2e.sh)
```

## Documentation
- [01 — Project Overview](./docs/01-project-overview/README.md)
- [02 — System Architecture](./docs/02-system-architecture/README.md)
- [03 — Frontend & Mobile](./docs/03-frontend/README.md)
- [04 — Backend Architecture](./docs/04-backend/README.md)
- [05 — Database & Flyway Migrations](./docs/05-database/README.md)
- [06 — API Reference](./docs/06-api-reference/README.md) ([OpenAPI](./docs/06-api-reference/openapi.yaml))
- [07 — Testing & Quality](./docs/07-testing-and-quality/README.md)
- [08 — Infrastructure & Deployment](./docs/08-infrastructure-and-deployment/README.md)
- [09 — Operations](./docs/09-operations/README.md)
- [10 — Project Status](./docs/10-project-status/README.md)
