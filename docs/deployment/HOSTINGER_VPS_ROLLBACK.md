# Hostinger VPS Rollback Procedure

1. **Rollback Application Containers via GitHub Actions:**
   - Trigger `.github/workflows/deploy-vps.yml` (`workflow_dispatch`) with `git_ref` set to the last known good commit SHA or tag.
2. **Manual Rollback on VPS:**
   ```bash
   cd /opt/f2c
   git fetch --all --tags
   git checkout <GOOD_COMMIT_OR_TAG>
   docker compose -f docker-compose.vps.yml build
   docker compose -f docker-compose.vps.yml up -d --remove-orphans
   curl -fsS http://127.0.0.1:8080/actuator/health
   ```
3. **Database Migration Note:**
   - Never delete or edit applied Flyway migrations (`V0001–V0039`). If a release included a schema migration that must be reverted, restore from the pre-deploy MySQL backup (`infrastructure/scripts/restore-vps.sh`) or deploy a forward-fix migration.
