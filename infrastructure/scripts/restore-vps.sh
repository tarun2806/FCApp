#!/usr/bin/env bash
set -euo pipefail

# Hostinger VPS restore helper for MySQL + product uploads.
# Usage: bash infrastructure/scripts/restore-vps.sh /var/backups/f2c/<TIMESTAMP>

if [ $# -lt 1 ]; then
  echo "Usage: $0 <backup-directory>"
  exit 1
fi

BACKUP_DIR="$1"
UPLOADS_DIR="${F2C_HOST_UPLOADS_DIR:-/data/f2c/uploads}"
COMPOSE_FILE="${F2C_COMPOSE_FILE:-docker-compose.vps.yml}"

SQL_GZ="$(find "$BACKUP_DIR" -maxdepth 1 -name 'mysql-*.sql.gz' | head -n 1)"
UPLOADS_TGZ="$(find "$BACKUP_DIR" -maxdepth 1 -name 'uploads-*.tar.gz' | head -n 1)"

if [ -z "$SQL_GZ" ]; then
  echo "Error: no mysql-*.sql.gz found in $BACKUP_DIR"
  exit 1
fi

echo "[1/2] Restoring MySQL from ${SQL_GZ}..."
gzip -dc "$SQL_GZ" | docker compose -f "$COMPOSE_FILE" exec -T mysql \
  sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot "$MYSQL_DATABASE"'

if [ -n "$UPLOADS_TGZ" ]; then
  echo "[2/2] Restoring uploads from ${UPLOADS_TGZ}..."
  mkdir -p "$(dirname "$UPLOADS_DIR")"
  tar -xzf "$UPLOADS_TGZ" -C "$(dirname "$UPLOADS_DIR")"
else
  echo "[2/2] No uploads archive in $BACKUP_DIR; skipping."
fi

echo "Restore complete."
