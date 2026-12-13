# Hostinger VPS Deployment Guide

## 1. Manual VPS Deployment

```bash
cd /opt/f2c
git clone https://github.com/tarun2806/FCApp.git .
cp .env.vps.example .env
# Populate .env with strong DB passwords, RS256 JWT keys, CORS origins, and API URLs
chmod 600 .env

docker compose -f docker-compose.vps.yml build
docker compose -f docker-compose.vps.yml up -d
curl -fsS http://127.0.0.1:8080/actuator/health
```

## 2. Automated GitHub Actions Deployment (`.github/workflows/deploy-vps.yml`)

The workflow runs `verify` (Compose validation, backend smoke test, web builds) and only executes `deploy` on `workflow_dispatch` when repository variable `VPS_DEPLOY_ENABLED` is `'true'`.

### Required GitHub Repository Secrets & Variables

| Name | Type | Description |
| --- | --- | --- |
| `VPS_DEPLOY_ENABLED` | Variable | Set `'true'` only after server & secrets are ready |
| `VPS_HOST` | Secret | Hostinger VPS IP or hostname |
| `VPS_USER` | Secret | Least-privilege deploy SSH user (e.g. `deploy`) |
| `VPS_PORT` | Secret | SSH port (default `22`) |
| `VPS_SSH_KEY` | Secret | Private ED25519 SSH key for `deploy` |
| `VPS_KNOWN_HOSTS` | Secret | Output of `ssh-keyscan -H <VPS_HOST>` (`StrictHostKeyChecking=yes`) |
| `VPS_APP_DIR` | Secret | Target directory on VPS (e.g. `/opt/f2c`) |
