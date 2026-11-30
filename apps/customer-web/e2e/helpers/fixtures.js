import { readFileSync, existsSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const OUT = join(here, '..', '.fixtures.json');

let cache = null;
function load() {
  if (!cache) {
    if (!existsSync(OUT)) throw new Error('e2e/.fixtures.json missing — did globalSetup run?');
    cache = JSON.parse(readFileSync(OUT, 'utf8'));
  }
  return cache;
}

/** Lazily-loaded seeded fixture manifest (written by global-setup). */
export const fixtures = new Proxy({}, {
  get: (_, prop) => load()[prop],
});
