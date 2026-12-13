# Hostinger VPS Backup & Restore Strategy

## 1. Automated Backups (`infrastructure/scripts/backup-vps.sh`)

- Dumps MySQL (`--single-transaction --routines --triggers`) to `/var/backups/f2c/<TIMESTAMP>/mysql-<TIMESTAMP>.sql.gz`.
- Archives persistent product images (`/data/f2c/uploads`) to `uploads-<TIMESTAMP>.tar.gz`.
- Prunes backup directories older than `14` days (`F2C_BACKUP_RETENTION_DAYS`).

Schedule daily at 02:30 UTC via root/deploy `crontab -e`:
```cron
30 2 * * * cd /opt/f2c && /usr/bin/env bash infrastructure/scripts/backup-vps.sh >> /var/log/f2c-backup.log 2>&1
```

## 2. Restore Procedure (`infrastructure/scripts/restore-vps.sh`)

```bash
cd /opt/f2c
bash infrastructure/scripts/restore-vps.sh /var/backups/f2c/<TIMESTAMP>
```

Verify restored tables and image URLs (`/uploads/products/...`) before reopening traffic.
