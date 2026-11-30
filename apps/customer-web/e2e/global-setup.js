import { writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

import { seedFixtures } from './helpers/admin.js';
import { adminToken } from './helpers/admin.js';
import { API } from './helpers/env.js';

const here = dirname(fileURLToPath(import.meta.url));
const OUT = join(here, '.fixtures.json');

/**
 * Playwright global setup: waits for the backend, seeds the deterministic
 * fixture manifest via the admin API, and writes e2e/.fixtures.json for specs.
 */
export default async function globalSetup() {
  // Wait for backend readiness (up to ~60s — compose cold start).
  const deadline = Date.now() + 60_000;
  let up = false;
  while (Date.now() < deadline) {
    try {
      const res = await fetch(`${API}/categories?size=1`);
      if (res.ok) { up = true; break; }
    } catch { /* not up yet */ }
    await new Promise((r) => setTimeout(r, 1000));
  }
  if (!up) throw new Error(`Backend not reachable at ${API} — start it before running e2e.`);

  // Warm admin token once so the manifest seed shares it.
  await adminToken();
  const manifest = await seedFixtures();
  writeFileSync(OUT, JSON.stringify(manifest, null, 2));
}
