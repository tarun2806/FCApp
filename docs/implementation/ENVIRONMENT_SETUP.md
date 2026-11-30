# Farmers2Customers — Development Environment Setup

**Version:** 1.0 (Phase 4) · Verified on this machine 2026-11-22.

## 1. Verified toolchain (actual state)

| Tool | Installed | Project requirement | Status |
|---|---|---|---|
| Git | present | — | ✅ repo initialised, baseline commit `0bbb445` on `main` |
| Java | **25.0.2** | Java 21 (`java.version=21`, README) | ⚠️ works — `mvn compile` passed targeting release 21; **recommend installing JDK 21 for parity with CI/prod** |
| Maven | 3.9.15 | 3.9+ | ✅ `mvn -B compile` green |
| Node.js | **25.2.1** | `.nvmrc` = 24 | ⚠️ `npm ci` succeeded but EBADENGINE warnings: several deps require `^22.12 ‖ ^24 ‖ >=26` — **Node 25 is outside supported range**. Switch to Node 24 (`nvm use` / `nvm install 24`) before implementation |
| npm | 11.6.2 | — | ✅ |
| Docker | 29.4.3 + Compose v5.1.3 | required | ✅ (daemon running — verify `docker compose up -d` when needed) |
| Expo/EAS | via npx | Expo ~58 | ✅ `npm ci` ok; `npx expo-doctor` → 20/20 checks passed |

## 2. Recommended local setup

```bash
# one-time
git clone <private-repo> && cd "F2C App"
nvm install 24 && nvm use            # match .nvmrc
# install JDK 21 (e.g. brew install openjdk@21) and set JAVA_HOME — optional but recommended

cp .env.example .env                 # set F2C_DB_PASSWORD + F2C_DB_ROOT_PASSWORD
docker compose up -d                 # MySQL 8 + Redis

# backend
cd backend && mvn spring-boot:run -Dspring-boot.run.profiles=dev   # :8080

# web apps
cd apps/customer-web && npm ci && npm run dev    # :5173
cd apps/admin-web   && npm ci && npm run dev     # :5174

# mobile
cd apps/mobile && npm ci && npm start            # Expo dev server
```

## 3. Environment files

- Root `.env` → docker compose (MySQL/Redis) + backend `dev` profile import.
- `backend/.env.example`, `apps/*/.env.example` — templates only; real values git-ignored.
- Profiles: `dev` (local), `staging`, `prod` — secrets via env vars; staging/prod via AWS Secrets Manager (no local secrets).

## 4. Verified commands

| Check | Command | Result (Phase 4) |
|---|---|---|
| Backend compile | `cd backend && mvn -B compile` | ✅ exit 0 |
| Backend full verify | `cd backend && mvn -B verify` | requires Docker for Testcontainers MySQL — run in CI/dev once migrations exist |
| Web install+test+build | `npm ci && npm test && npm run build` (each app) | ✅ both apps green |
| Mobile deps+doctor | `npm ci && npx expo-doctor` | ✅ 20/20 |
| Services | `docker compose up -d` | config present; verify at first backend run |

## 5. Version pinning policy

- `.nvmrc` = Node 24 (LTS); CI already pins `node-version: '24'` in all web/mobile workflows ✅ — keep them in sync.
- Java: align on 21 everywhere (CI temurin-21 already; local JDK 21 recommended).
- `package-lock.json` committed → `npm ci` only (never `npm install` in CI).
- Maven: no version ranges; Spring Boot parent pins deps.
- Expo SDK ~58 / RN 0.88 — upgrade via `npx expo install --fix` only.

## 6. Known environment gaps to fix before Phase 5

1. **Node 24** — current Node 25 triggers EBADENGINE warnings on RN/Expo/Vite transitive deps.
2. **JDK 21** — Java 25 compiles today but diverges from CI/prod runtime.
3. Git identity: baseline commit used Devin identity; configure your own `user.name`/`user.email` for future commits.
4. Remote: repo is local-only — create private GitHub remote when ready (workflows reference GitHub Actions).
