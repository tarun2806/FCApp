#!/usr/bin/env bash
# scripts/e2e.sh — run the Playwright suites against the REAL applications
# backed by a disposable database created per run. Nothing persists:
#   - fresh `f2c_e2e` schema on the dev MySQL container (:3308), dropped on exit
#     (a throwaway mysql container was tried first but Docker Desktop on this
#     host kept restarting/killing it — schema-per-run gives the same isolation)
#   - same backend code (mvn spring-boot:run) on :18082 with F2C_ENV_LABEL=e2e
#   - same customer-web vite on :5199 and admin-web vite on :5298
#   - Flyway migrates the disposable schema on backend boot;
#     BootstrapAdminRunner creates a throwaway SUPER_ADMIN inside it
# The dev database `f2c` @ :3308 and dev servers (:8082/:5173/:5174) are
# never touched. assertDisposableTarget() in e2e/helpers/env.js is the
# fail-safe: seeding aborts unless the backend reports env="e2e".
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BACKEND_PORT=18082
WEB_PORT=5199
ADMIN_PORT=5298
# GNU mktemp requires X's in the template; macOS mktemp -t appends them.
# Use an explicit template under $TMPDIR so the script works on both.
BACKEND_LOG="$(mktemp "${TMPDIR:-/tmp}/f2c-e2e-backend.XXXXXX")"
VITE_LOG="$(mktemp "${TMPDIR:-/tmp}/f2c-e2e-vite.XXXXXX")"
ADMIN_VITE_LOG="$(mktemp "${TMPDIR:-/tmp}/f2c-e2e-admin-vite.XXXXXX")"
API_BASE="http://localhost:${BACKEND_PORT}/api/v1"

MYSQL_ROOT_PASSWORD="${F2C_DB_ROOT_PASSWORD:-f2c-root-password}"
DB_NAME="f2c_e2e"
DB_USERNAME="${F2C_DB_USERNAME:-f2c}"
DB_PASSWORD="${F2C_DB_PASSWORD:-f2c-dev-password}"
ADMIN_EMAIL="e2e-admin@f2c.local"
ADMIN_PASSWORD="$(openssl rand -hex 12)"

MVN_PID=""
cleanup() {
  for port in "$BACKEND_PORT" "$WEB_PORT" "$ADMIN_PORT"; do
    lsof -tiTCP:"$port" -sTCP:LISTEN 2>/dev/null | xargs kill 2>/dev/null || true
  done
  [ -n "$MVN_PID" ] && kill "$MVN_PID" 2>/dev/null || true
  docker exec -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" f2c-mysql-3308 \
    mysql -uroot -e "DROP SCHEMA IF EXISTS \`$DB_NAME\`" >/dev/null 2>&1 || true
  echo "e2e: teardown complete (logs: $BACKEND_LOG, $VITE_LOG, $ADMIN_VITE_LOG)"
}
trap cleanup EXIT

for port in "$BACKEND_PORT" "$WEB_PORT" "$ADMIN_PORT"; do
  if lsof -nP -iTCP:"$port" -sTCP:LISTEN >/dev/null 2>&1; then
    echo "e2e: port $port already in use — stop that process or pick another port" >&2
    exit 1
  fi
done

echo "e2e: waiting for authenticated MySQL on f2c-mysql-3308 ..."
for i in $(seq 1 30); do
  if docker exec -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" f2c-mysql-3308 \
    mysql -uroot -e "SELECT 1" >/dev/null 2>&1; then
    break
  fi
  if [ "$i" = 30 ]; then
    echo "e2e: MySQL on f2c-mysql-3308 did not accept authenticated SQL" >&2
    docker ps --filter "name=f2c-mysql-3308" >&2 || true
    docker logs --tail 30 f2c-mysql-3308 >&2 || true
    exit 1
  fi
  sleep 2
done

echo "e2e: recreating disposable schema $DB_NAME on dev MySQL (:3308) ..."
docker exec -i -e MYSQL_PWD="$MYSQL_ROOT_PASSWORD" f2c-mysql-3308 mysql -uroot <<SQL
DROP SCHEMA IF EXISTS \`$DB_NAME\`;
CREATE SCHEMA \`$DB_NAME\`;
CREATE USER IF NOT EXISTS '$DB_USERNAME'@'%' IDENTIFIED BY '$DB_PASSWORD';
GRANT ALL PRIVILEGES ON \`$DB_NAME\`.* TO '$DB_USERNAME'@'%';
FLUSH PRIVILEGES;
SQL

echo "e2e: starting backend on :$BACKEND_PORT (env=e2e, db=$DB_NAME@3308) ..."
cd "$ROOT/backend"
PORT=$BACKEND_PORT \
F2C_DB_URL="jdbc:mysql://localhost:3308/$DB_NAME?connectionTimeZone=UTC" \
F2C_DB_USERNAME="$DB_USERNAME" \
F2C_DB_PASSWORD="$DB_PASSWORD" \
F2C_COOKIE_SECURE=false \
F2C_PAYMENTS_ONLINE_ENABLED=false \
F2C_DEV_OTP=on \
F2C_RATE_LIMIT_ENABLED=false \
F2C_SECURITY_MFA_REQUIRED_FOR_PRIVILEGED=false \
F2C_CORS_ORIGINS="http://localhost:5173,http://localhost:5174,http://localhost:$WEB_PORT,http://localhost:$ADMIN_PORT" \
F2C_ENV_LABEL=e2e \
F2C_BOOTSTRAP_ADMIN_EMAIL="$ADMIN_EMAIL" \
F2C_BOOTSTRAP_ADMIN_PASSWORD="$ADMIN_PASSWORD" \
F2C_BOOTSTRAP_ADMIN_NAME='E2E Admin' \
mvn -q spring-boot:run -Dspring-boot.run.profiles=dev >"$BACKEND_LOG" 2>&1 &
MVN_PID=$!
cd "$ROOT"

echo "e2e: waiting for backend ..."
last_body=""
for i in $(seq 1 120); do
  last_body="$(curl -s --max-time 3 "$API_BASE/environment" 2>/dev/null || true)"
  case "$last_body" in
    *'"env":"e2e"'*) break ;;
  esac
  kill -0 "$MVN_PID" 2>/dev/null || { echo "e2e: backend process died — see $BACKEND_LOG" >&2; exit 1; }
  [ "$i" = 120 ] && { echo "e2e: backend did not come up — last response: [$last_body] — see $BACKEND_LOG" >&2; exit 1; }
  sleep 2
done
echo "e2e: backend up (env=e2e)"

echo "e2e: starting customer-web on :$WEB_PORT and admin-web on :$ADMIN_PORT ..."
(cd "$ROOT/apps/customer-web" && VITE_API_BASE_URL="$API_BASE" npx vite --port "$WEB_PORT" --strictPort >"$VITE_LOG" 2>&1) &
(cd "$ROOT/apps/admin-web" && VITE_API_BASE_URL="$API_BASE" npx vite --port "$ADMIN_PORT" --strictPort >"$ADMIN_VITE_LOG" 2>&1) &

for i in $(seq 1 30); do
  curl -sf -o /dev/null "http://localhost:$WEB_PORT/" && curl -sf -o /dev/null "http://localhost:$ADMIN_PORT/" && break
  [ "$i" = 30 ] && { echo "e2e: vite servers did not come up — see $VITE_LOG / $ADMIN_VITE_LOG" >&2; exit 1; }
  sleep 1
done

status=0

echo "e2e: running customer-web Playwright suite ..."
(cd "$ROOT/apps/customer-web" && \
  E2E_BASE_URL="http://localhost:$WEB_PORT" \
  E2E_API_URL="$API_BASE" \
  F2C_ADMIN_EMAIL="$ADMIN_EMAIL" \
  F2C_ADMIN_PASSWORD="$ADMIN_PASSWORD" \
  F2C_BACKEND_LOG="$BACKEND_LOG" \
  npx playwright test) || status=$?

echo "e2e: running admin-web Playwright suite ..."
(cd "$ROOT/apps/admin-web" && \
  E2E_BASE_URL="http://localhost:$ADMIN_PORT" \
  F2C_ADMIN_EMAIL="$ADMIN_EMAIL" \
  F2C_ADMIN_PASSWORD="$ADMIN_PASSWORD" \
  npx playwright test) || { echo "e2e: admin-web suite failed"; status=1; }

exit "$status"
