# Hostinger VPS Environment Variables Reference

Template: [`.env.vps.example`](../../.env.vps.example) (VPS) | [`.env.example`](../../.env.example) (Local Dev)

| Variable | Required | Default (`VPS`) | Purpose |
| --- | --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | Yes | `prod` | Activates production Spring configuration |
| `F2C_DB_NAME` | Yes | `f2c` | MySQL schema name |
| `F2C_DB_USERNAME` | Yes | `f2c` | MySQL application user |
| `F2C_DB_PASSWORD` | Yes | — | Strong MySQL password |
| `F2C_DB_ROOT_PASSWORD` | Yes | — | Strong MySQL root password |
| `F2C_JWT_PRIVATE_KEY` | Yes | — | RS256 private signing key |
| `F2C_JWT_PUBLIC_KEY` | Yes | — | RS256 public verification key |
| `F2C_CORS_ORIGINS` | Yes | — | Allowed web origins (`https://example.com,https://admin.example.com`) |
| `F2C_COOKIE_SECURE` | Yes | `true` | Requires HTTPS for `HttpOnly` refresh cookie |
| `F2C_TRUSTED_PROXIES` | Yes | `127.0.0.1,172.16.0.0/12` | Host Nginx reverse proxy CIDR |
| `F2C_STORAGE_BACKEND` | Yes | `local` | Local persistent disk storage on VPS |
| `F2C_HOST_UPLOADS_DIR` | Yes | `/data/f2c/uploads` | Host path mounted to `/data/uploads` |
| `F2C_RATE_LIMIT_BACKEND` | No | `local` | `local` (single VPS) or `redis` (with `--profile redis`) |
| `VITE_CUSTOMER_API_BASE_URL` | Build | `https://api.example.com/api/v1` | Customer web API base URL |
| `VITE_ADMIN_API_BASE_URL` | Build | `https://api.example.com/api/v1` | Admin web API base URL |
| `EXPO_PUBLIC_API_BASE_URL` | Mobile Build | — | Public HTTPS API URL for `apps/mobile` |
| `F2C_PAYMENTS_ONLINE_ENABLED` | No | `false` | Enables Razorpay checkout when keys are set |
| `F2C_GEO_GOOGLE_API_KEY` | No | `""` | Server-side Google Geocoding key (`F2C_GEO_PROVIDER=auto`) |
