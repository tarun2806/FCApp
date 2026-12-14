# Phase 0 — Dependency-Aware Implementation Backlog (Phases 1–7)

| Phase | Scope | Key Deliverables & Acceptance Criteria | Blocking Dependencies |
|---|---|---|---|
| **Phase 1 [P0]** | **Privileged MFA Enrollment-First Flow** | Add safe enrollment-first policy for `SUPER_ADMIN` / `BUSINESS_OWNER` (e.g., restricted `MFA_ENROLLMENT_REQUIRED` step or Admin banner/grace policy without breaking existing automated E2E/integration seeds) + integration tests. | None |
| **Phase 2 [P1]** | **Rich Product Metadata Clearing & Admin/Backend Parity** | Define explicit clearing semantics between `ProductFormPage.jsx` and `CatalogAdminService.applyRichMetadata()` (e.g., empty string `""` clears nullable text columns while `null` leaves omitted fields unchanged, or explicit `PUT` replacement) + integration & Vitest tests proving every field can be cleared. | None |
| **Phase 3 [P1]** | **Mobile Metadata & `highlights` Parity** | Render `product.highlights` in `apps/mobile/src/screens/ProductScreen.js` matching `ProductHighlights.jsx`, verify Android Expo export, and add unit/render tests. | Phase 2 (for full metadata round-trip) |
| **Phase 4 [P2]** | **OpenAPI & Documentation Synchronization** | Update `docs/06-api-reference/openapi.yaml` (add `/auth/staff/mfa/*` and `V0039` rich product metadata), `README.md` (`Expo ~58.1.0 / RN 0.88.1`, `V0001–V0040`), and `docs/10-project-status/README.md`. | Phases 1–2 |
| **Phase 5 [P2/P3]** | **MCP Write Confirmation & Auth Isolation Hardening** | Optional server-issued confirmation nonce for MCP writes and strict `/auth/mobile/*` separation if desired. | Phase 1 |
| **Phase 6 [P2]** | **VPS Infra & CI Alignment** | Finalize and validate user's Hostinger VPS Compose + Nginx + `deploy-vps.yml` + `infra.yml` once ready to commit; verify `security.yml` (`Gitleaks`, `Semgrep`, `Trivy`) remains green. | User VPS commit readiness |
| **Phase 7 [P1/P2]** | **Full Regression & Device Verification** | Full `mvn test`, `bash scripts/e2e.sh`, `customer-web`, `admin-web`, `mobile` tests/export, plus Android emulator/device smoke check. | Phases 1–6 |
