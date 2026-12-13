# 08 — Infrastructure & Deployment

## Local Development Stack (`docker-compose.yml`)
- `mysql:8.0` (`f2c-mysql-3308` on `127.0.0.1:3308`, persistent volume `f2c-mysql-data`)
- `redis:7-alpine` (`f2capp-redis-1` on `127.0.0.1:6379`)
- `backend/Dockerfile`: Multi-stage `maven:3.9-eclipse-temurin-21` → `eclipse-temurin:21-jre-alpine`, non-root `f2c` user, `HEALTHCHECK` on `/actuator/health`, port `8080`.

## Hostinger VPS Target Deployment (Active Architecture)
- **Compose Stack:** [`docker-compose.vps.yml`](../../docker-compose.vps.yml) (internal bridge network, MySQL persistent volume, `/data/f2c/uploads` product image mount, optional `redis` profile, `customer-web` & `admin-web` Nginx containers).
- **Reverse Proxy:** [`infrastructure/nginx/hostinger-vps.conf`](../../infrastructure/nginx/hostinger-vps.conf)
- **Backup & Restore:** [`infrastructure/scripts/backup-vps.sh`](../../infrastructure/scripts/backup-vps.sh), [`restore-vps.sh`](../../infrastructure/scripts/restore-vps.sh)
- **Full Guides:** See [`docs/deployment/`](../deployment/HOSTINGER_VPS_ARCHITECTURE.md).

## Archived AWS Terraform (`infrastructure/archive/aws-terraform/`)
- Archived legacy AWS Terraform definitions (`main.tf`, `variables.tf`, `versions.tf`). **Not used by F2C.**
