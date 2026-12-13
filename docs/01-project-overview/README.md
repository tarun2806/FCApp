# 01 — Project Overview

## Business Purpose
**Farmers2Customers (F2C)** is a hyperlocal farm-to-doorstep grocery and fresh produce platform built around **outlet-scoped** inventory, pricing, serviceability, and fulfilment. Customers discover the nearest active outlet serving their delivery coordinates/zone, browse outlet-specific availability and pricing, and place Cash-on-Delivery (COD) or Razorpay-backed orders.

## Applications & Modules
| Surface | Stack | Path |
|---|---|---|
| Customer Web | React 19, Vite 6, React Router 7, Tailwind CSS 4, Motion, MapLibre GL | `apps/customer-web/` |
| Admin Web | React 19, Vite 6, React Router 7, Tailwind CSS 4, Motion, MapLibre GL / Leaflet | `apps/admin-web/` |
| Mobile App | Expo 55, React Native 0.83, React Navigation 7, Expo SecureStore | `apps/mobile/` |
| Backend API | Java 21, Spring Boot 4.1.3, Spring Security, JPA/Hibernate, Flyway, MySQL 8, Redis 7 | `backend/` |
| Infrastructure | Docker Compose (local/CI), Terraform (AWS IaC, not yet deployed) | `docker-compose.yml`, `infrastructure/terraform/` |

## Feature Status Summary
| Feature Area | Status | Notes |
|---|---|---|
| Customer OTP Auth & Guest Cart Migration | Implemented | Phone OTP (`+91`), RS256 JWT + HttpOnly refresh cookie, guest-to-user cart merge |
| Location Discovery & Delivery Zones | Implemented | Polygon + radius serviceability (`store_service_areas`, `delivery_zones`), OSRM road-distance fallback |
| Outlet-Scoped Catalogue, Pricing & Inventory | Implemented | `store_products`, `store_product_prices`, `store_inventory` with pessimistic locking & reservations |
| Checkout, COD & Razorpay Payments/Refunds | Implemented | Idempotent order placement, Razorpay signature & webhook verification, 2-phase refund |
| Delivery Dispatch & Tracking | Implemented (Mock/Adapter-gated) | Internal + Shiprocket Quick adapters; live external credentials required for prod |
| Admin RBAC, Audit Logs & Bulk CSV Imports | Implemented | Role-based outlet scoping (`OutletGuard`, `OutletScopeService`), `audit_logs` |
| External OTP/Email & AWS Deployment | Config-only / Stubbed in Dev | MSG91/SES gated by profiles; Terraform AWS stack not yet applied |
