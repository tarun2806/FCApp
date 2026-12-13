# Hostinger VPS Target Architecture — Farmers2Customers (F2C)

**Hosting Decision:** Single Hostinger VPS (Ubuntu LTS + Docker Engine + Docker Compose + Nginx + Certbot).  
**Status:** Prepared for future deployment (not yet provisioned).

---

## 1. Architecture Diagram

```text
Internet
  |
Domain DNS (example.com, admin.example.com, api.example.com)
  |
Host Nginx Reverse Proxy (Ports 80 / 443, HTTPS via Certbot)
  |-- example.com        -> 127.0.0.1:3001 (customer-web Nginx container)
  |-- admin.example.com  -> 127.0.0.1:3002 (admin-web Nginx container)
  |-- api.example.com    -> 127.0.0.1:8080 (Spring Boot backend container)
  |-- /uploads/products/ -> 127.0.0.1:8080/uploads/products/
  |
Docker Compose (docker-compose.vps.yml, internal bridge network: f2c-internal)
  |-- backend       (Spring Boot 4.1.3 / Java 21, port 127.0.0.1:8080)
  |-- mysql         (MySQL 8.0, internal only — NO public port)
  |-- redis         (Optional profile "redis", internal only — NO public port)
  |-- customer-web  (React 19 Vite static build on Nginx, 127.0.0.1:3001)
  |-- admin-web     (React 19 Vite static build on Nginx, 127.0.0.1:3002)

Persistent Host Storage:
  |-- Docker volume: f2c-vps-mysql-data -> /var/lib/mysql
  |-- Host bind mount: /data/f2c/uploads -> /data/uploads (product images)
  |-- Backup dir: /var/backups/f2c (outside active DB/upload paths)

Mobile App (Expo / React Native):
  |-- Connects over HTTPS to https://api.example.com/api/v1 (EXPO_PUBLIC_API_BASE_URL)
```

---

## 2. Key Design Decisions

- **No AWS Infrastructure:** `infrastructure/terraform/` has been archived to `infrastructure/archive/aws-terraform/`.
- **Optional Redis:** Single-VPS deployments run `F2C_RATE_LIMIT_BACKEND=local` (`LocalRateLimiter`) without Redis. If horizontal scaling or shared rate-limiting is later needed, enable `--profile redis`.
- **Local Persistent Uploads:** `F2C_STORAGE_BACKEND=local` stores product images under `/data/f2c/uploads/products/{id}/{uuid}.{ext}`, preserving `/uploads/products/...` URLs across container rebuilds.
