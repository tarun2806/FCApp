#!/usr/bin/env bash
set -euo pipefail

# Hostinger VPS automated backup for MySQL + persistent product uploads.
# Usage: bash infrastructure/scripts/backup-vps.sh

BACKUP_ROOT="${F2C_BACKUP_DIR:-/var/backups/f2c}"
UPLOADS_DIR="${F2C_HOST_UPLOADS_DIR:-/data/f2c/uploads}"
COMPOSE_FILE="${F2C_COMPOSE_FILE:-docker-compose.vps.yml}"
RETENTION_DAYS="${F2C_BACKUP_RETENTION_DAYS:-14}"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
DEST="${BACKUP_ROOT}/${STAMP}"

mkdir -p "$DEST"

echo "[1/3] Dumping MySQL database..."
docker compose -f "$COMPOSE_FILE" exec -T mysql \
  sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -uroot --single-transaction --routines --triggers "$MYSQL_DATABASE"' \
  | gzip -c > "${DEST}/mysql-${STAMP}.sql.gz"

echo "[2/3] Archiving product uploads from ${UPLOADS_DIR}..."
if [ -d "$UPLOADS_DIR" ]; then
  tar -czf "${DEST}/uploads-${STAMP}.tar.gz" -C "$(dirname "$UPLOADS_DIR")" "$(basename "$UPLOADS_DIR")"
else
  echo "Warning: uploads directory ${UPLOADS_DIR} not found; skipping."
fi

echo "[3/3] Pruning backups older than ${RETENTION_DAYS} days..."
find "$BACKUP_ROOT" -mindepth 1 -maxdepth 1 -type d -mtime +"$RETENTION_DAYS" -exec rm -rf {} +

echo "Backup complete: ${DEST}"
