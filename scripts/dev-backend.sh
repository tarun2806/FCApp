#!/usr/bin/env bash
# scripts/dev-backend.sh — start the Spring Boot backend on :8082 using .env
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
if [ -f "$ROOT/.env" ]; then
  set -a
  # shellcheck disable=SC1091
  source "$ROOT/.env"
  set +a
fi

export PORT="${PORT:-8082}"
export F2C_DB_PORT="${F2C_DB_PORT:-3308}"
export F2C_DB_NAME="${F2C_DB_NAME:-f2c}"
export F2C_DB_USERNAME="${F2C_DB_USERNAME:-f2c}"
export F2C_DB_PASSWORD="${F2C_DB_PASSWORD:-f2c-dev-password}"
export F2C_DB_URL="${F2C_DB_URL:-jdbc:mysql://localhost:${F2C_DB_PORT}/${F2C_DB_NAME}?connectionTimeZone=UTC}"
export F2C_COOKIE_SECURE="${F2C_COOKIE_SECURE:-false}"
export F2C_ENV_LABEL="${F2C_ENV_LABEL:-dev}"
export F2C_DEV_OTP="${F2C_DEV_OTP:-on}"
export F2C_CORS_ORIGINS="${F2C_CORS_ORIGINS:-http://localhost:5173,http://localhost:5174}"

cd "$ROOT/backend"
exec mvn spring-boot:run -Dspring-boot.run.profiles=dev
