#!/usr/bin/env node
/**
 * Splits 2x2 multi-angle product grid images into 4 separate angle images
 * and uploads them to the matching product via the Farmers2Customers Admin API.
 *
 * Usage:
 *   node scripts/split-and-upload-product-images.mjs --dir ./product-grids \
 *     --email admin@farmers2customers.co.in --password <password> [--dry-run] [--replace] [--inset 0.02]
 *
 * File naming:
 *   Name each 2x2 image by SKU (e.g. DAI-004.png, FRU-001.jpg) or product name/slug
 *   (e.g. Egg.png, apple.jpg, Banana Elaichi (Yelakki).png).
 */

import crypto from 'node:crypto';
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

const EXTS = new Set(['.png', '.jpg', '.jpeg', '.webp']);

const ALIASES = {
  lrmon: 'Lemon',
  gauvared: 'Guava Red',
  gauvawhite: 'Guava White',
  pomogranate: 'Pomegranate',
  pulmsimported: 'Plum Imported',
  bananaelaichicollage: 'Banana Elaichi (Yelakki)',
  dragonfruitimportedwhite: 'Dragon Fruit White',
  avocadobutterfruit: 'Avocado / Butter Fruit',
  chikoosapota: 'Chikoo / Sapota',
  gooseberryamla: 'Gooseberry (Amla)',
  rossandrakanakambara: 'Crossandra / Kanakambara',
  freshcoriander: 'Coriander',
  maranthusleavesdantu: 'Amaranthus Leaves / Dantu',
  nandinipaneer: 'Paneer',
  nandhinidmilk: 'Milk',
  nandhinidcurd: 'Curd',
  cuminseedsjeera: 'Cumin Seeds',
  fennelseedssaunf: 'Fennel Seeds',
  fenugreekseedsmethi: 'Fenugreek Seeds',
  tamarindhunasehannu: 'Tamarind',
  turmericpowderarisinapudi: 'Turmeric Powder',
  vibrantredchillipowdercollage: 'Chilli Powder',
  ivygourd: 'Tonde Kai / Ivy Gourd',
};

function parseArgs(argv) {
  const out = {
    dir: '',
    apiBase: process.env.F2C_API_BASE || 'http://localhost:8082/api/v1',
    email: process.env.F2C_ADMIN_EMAIL || '',
    password: process.env.F2C_ADMIN_PASSWORD || '',
    token: process.env.F2C_TOKEN || '',
    preferSkuPrefix: '',
    inset: 0.015,
    replace: false,
    dryRun: false,
    localDb: false,
    noSplit: false,
  };
  for (let i = 2; i < argv.length; i++) {
    const a = argv[i];
    if (a === '--dir') out.dir = argv[++i] || '';
    else if (a === '--api') out.apiBase = (argv[++i] || '').replace(/\/+$/, '');
    else if (a === '--email') out.email = argv[++i] || '';
    else if (a === '--password') out.password = argv[++i] || '';
    else if (a === '--token') out.token = argv[++i] || '';
    else if (a === '--prefer-sku-prefix') out.preferSkuPrefix = (argv[++i] || '').toUpperCase();
    else if (a === '--inset') out.inset = Number(argv[++i] || 0.015);
    else if (a === '--replace') out.replace = true;
    else if (a === '--dry-run') out.dryRun = true;
    else if (a === '--local-db') out.localDb = true;
    else if (a === '--no-split') out.noSplit = true;
  }
  return out;
}

const norm = (s) => String(s || '').toLowerCase().replace(/[^a-z0-9]+/g, '');

async function login(apiBase, email, password) {
  const res = await fetch(`${apiBase}/auth/staff/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  });
  if (!res.ok) {
    throw new Error(`Staff login failed (${res.status}): ${await res.text()}`);
  }
  const data = await res.json();
  return data.accessToken;
}

async function fetchAllProducts(apiBase, token) {
  const products = [];
  let page = 0;
  while (true) {
    const res = await fetch(`${apiBase}/admin/products?page=${page}&size=100`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    if (!res.ok) {
      throw new Error(`Failed to fetch products (${res.status}): ${await res.text()}`);
    }
    const data = await res.json();
    const content = data.content || [];
    products.push(...content);
    const totalPages = data.page?.totalPages ?? data.totalPages ?? 1;
    if (++page >= totalPages || content.length === 0) break;
  }
  return products;
}

function split2x2WithFfmpeg(inputFile, outDir, inset) {
  const pad = Math.min(Math.max(inset, 0), 0.12);
  const keep = (0.5 - pad * 2).toFixed(4);
  const leftX = pad.toFixed(4);
  const rightX = (0.5 + pad).toFixed(4);
  const topY = pad.toFixed(4);
  const botY = (0.5 + pad).toFixed(4);

  const crops = [
    { name: 'angle-1.jpg', x: leftX, y: topY },
    { name: 'angle-2.jpg', x: rightX, y: topY },
    { name: 'angle-3.jpg', x: leftX, y: botY },
    { name: 'angle-4.jpg', x: rightX, y: botY },
  ];

  return crops.map((c) => {
    const outPath = path.join(outDir, c.name);
    execFileSync(
      'ffmpeg',
      [
        '-y',
        '-loglevel', 'error',
        '-i', inputFile,
        '-vf', `crop=iw*${keep}:ih*${keep}:iw*${c.x}:ih*${c.y}`,
        '-q:v', '2',
        outPath,
      ],
      { stdio: 'pipe' },
    );
    return outPath;
  });
}

async function fetchExistingImageIds(apiBase, token, productId) {
  const res = await fetch(`${apiBase}/admin/products/${productId}`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!res.ok) return [];
  const detail = await res.json();
  return (detail.images || []).map((img) => img.id).filter(Boolean);
}

async function deleteImageById(apiBase, token, productId, imageId) {
  const res = await fetch(`${apiBase}/admin/products/${productId}/images/${imageId}`, {
    method: 'DELETE',
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!res.ok) {
    throw new Error(`Failed to delete image ${imageId} for product ${productId} (${res.status})`);
  }
}

function validateImageParts(parts) {
  const maxBytes = 10 * 1024 * 1024;
  for (const part of parts) {
    if (!fs.existsSync(part)) throw new Error(`Missing generated image file: ${part}`);
    const stat = fs.statSync(part);
    if (stat.size <= 0) throw new Error(`Empty image file: ${part}`);
    if (stat.size > maxBytes) throw new Error(`Image file exceeds 10MB limit: ${part}`);
  }
}

export function buildProductIndex(products) {
  const byId = new Map();
  const bySku = new Map();
  const bySlug = new Map();
  const byName = new Map();
  const add = (map, k, p) => {
    const nk = norm(k);
    if (!nk) return;
    const list = map.get(nk) || [];
    list.push(p);
    map.set(nk, list);
  };
  for (const p of products || []) {
    if (p.id != null) byId.set(String(p.id), p);
    add(bySku, p.sku, p);
    add(bySlug, p.slug, p);
    add(byName, p.name, p);
  }
  return { byId, bySku, bySlug, byName };
}

export function resolveProduct(stem, index, preferSkuPrefix = '') {
  const asciiStem = String(stem || '').replace(/[^\x20-\x7E]/g, '').trim();
  const idMatch = asciiStem.match(/^(?:#|id:)?(\d+)$/i);
  if (idMatch && index.byId.has(idMatch[1])) {
    return { status: 'MATCH', product: index.byId.get(idMatch[1]), candidates: [index.byId.get(idMatch[1])] };
  }

  const key = norm(ALIASES[norm(asciiStem)] || asciiStem);
  if (!key) return { status: 'NONE', product: null, candidates: [] };

  for (const map of [index.bySku, index.byName, index.bySlug]) {
    let matches = map.get(key);
    if (!matches || matches.length === 0) continue;
    if (matches.length === 1) {
      return { status: 'MATCH', product: matches[0], candidates: matches };
    }
    if (preferSkuPrefix) {
      const filtered = matches.filter((m) => String(m.sku || '').toUpperCase().startsWith(preferSkuPrefix.toUpperCase()));
      if (filtered.length === 1) {
        return { status: 'MATCH', product: filtered[0], candidates: filtered };
      }
      if (filtered.length > 1) matches = filtered;
    }
    return { status: 'AMBIGUOUS', product: null, candidates: matches };
  }
  return { status: 'NONE', product: null, candidates: [] };
}

async function uploadImage(apiBase, token, productId, filePath, altText, sortOrder) {
  const bytes = fs.readFileSync(filePath);
  const form = new FormData();
  form.append('file', new Blob([bytes], { type: 'image/jpeg' }), path.basename(filePath));
  form.append('altText', altText);
  form.append('sortOrder', String(sortOrder));

  const res = await fetch(`${apiBase}/admin/products/${productId}/images`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
    body: form,
  });
  if (!res.ok) {
    throw new Error(`Upload failed for product ${productId} (${res.status}): ${await res.text()}`);
  }
  return res.json();
}

function fetchAllProductsLocal() {
  const out = execFileSync(
    'docker',
    [
      'exec', 'f2c-mysql-3308', 'mysql', '-uf2c', '-pf2c-dev-password', '-D', 'f2c',
      '--batch', '--raw', '-N',
      '-e', "SELECT id, sku, slug, name FROM products;",
    ],
    { encoding: 'utf8' },
  );
  return out
    .split(/\r?\n/)
    .filter(Boolean)
    .map((line) => {
      const [id, sku, slug, name] = line.split('\t');
      return { id: Number(id), sku, slug, name };
    });
}

function saveImagesLocal(product, parts, replace) {
  validateImageParts(parts);
  const destDir = path.join(process.cwd(), 'backend', 'uploads', 'products', String(product.id));
  fs.mkdirSync(destDir, { recursive: true });
  const sqlLines = ['START TRANSACTION;'];
  if (replace) {
    sqlLines.push(`DELETE FROM product_images WHERE product_id = ${product.id};`);
  }
  for (let i = 0; i < parts.length; i++) {
    const filename = `${crypto.randomUUID()}.jpg`;
    const destPath = path.join(destDir, filename);
    fs.copyFileSync(parts[i], destPath);
    if (!fs.existsSync(destPath) || fs.statSync(destPath).size <= 0) {
      throw new Error(`Failed to copy image to ${destPath}`);
    }
    const url = `/uploads/products/${product.id}/${filename}`;
    const alt = `${product.name} - angle ${i + 1}`.replace(/'/g, "''");
    const isPrimary = i === 0 ? 1 : 0;
    sqlLines.push(
      `INSERT INTO product_images (product_id, variant_id, image_url, alt_text, sort_order, is_primary, created_at) VALUES (${product.id}, NULL, '${url}', '${alt}', ${i}, ${isPrimary}, UTC_TIMESTAMP(6));`,
    );
  }
  sqlLines.push('COMMIT;');
  execFileSync(
    'docker',
    ['exec', '-i', 'f2c-mysql-3308', 'mysql', '-uf2c', '-pf2c-dev-password', '-D', 'f2c'],
    { input: sqlLines.join('\n'), stdio: ['pipe', 'pipe', 'pipe'] },
  );
}

async function main() {
  const args = parseArgs(process.argv);
  if (!args.dir || !fs.existsSync(args.dir)) {
    console.error('Usage: node scripts/split-and-upload-product-images.mjs --dir <folder> [--email ... --password ... | --local-db] [--dry-run] [--replace]');
    process.exit(1);
  }

  let token = args.token;
  if (!args.localDb && !token) {
    if (!args.email || !args.password) {
      console.error('Provide --token, --email/--password, or --local-db.');
      process.exit(1);
    }
    token = await login(args.apiBase, args.email, args.password);
  }

  const products = args.localDb ? fetchAllProductsLocal() : await fetchAllProducts(args.apiBase, token);
  const index = buildProductIndex(products);

  const files = fs.readdirSync(args.dir)
    .filter((f) => EXTS.has(path.extname(f).toLowerCase()))
    .sort();

  let matched = 0;
  let unmatched = 0;
  let ambiguous = 0;
  for (const file of files) {
    const stem = path.basename(file, path.extname(file));
    if (/(ca?tegory|catalog)\s*logo/i.test(stem)) {
      console.log(`[LOGO] Skipping category logo "${file}"`);
      continue;
    }
    const resolution = resolveProduct(stem, index, args.preferSkuPrefix);
    if (resolution.status === 'AMBIGUOUS') {
      ambiguous++;
      const list = resolution.candidates.map((c) => `#${c.id} ${c.sku} (${c.name})`).join(', ');
      console.error(`[AMBIGUOUS] Multiple products match "${file}": ${list}. Use SKU or ID filename to disambiguate.`);
      continue;
    }
    if (resolution.status !== 'MATCH') {
      console.warn(`[SKIP] No product match for "${file}"`);
      unmatched++;
      continue;
    }
    const product = resolution.product;
    matched++;
    console.log(`[MATCH] "${file}" -> #${product.id} ${product.sku} (${product.name})`);
    if (args.dryRun) continue;

    const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'f2c-split-'));
    try {
      let parts;
      if (args.noSplit) {
        const singleOut = path.join(tmpDir, 'single.jpg');
        execFileSync('ffmpeg', ['-y', '-loglevel', 'error', '-i', path.join(args.dir, file), '-q:v', '2', singleOut], { stdio: 'pipe' });
        parts = [singleOut];
      } else {
        parts = split2x2WithFfmpeg(path.join(args.dir, file), tmpDir, args.inset);
      }
      validateImageParts(parts);
      if (args.localDb) {
        saveImagesLocal(product, parts, args.replace);
      } else {
        const previousIds = args.replace ? await fetchExistingImageIds(args.apiBase, token, product.id) : [];
        const uploadedIds = [];
        try {
          for (let i = 0; i < parts.length; i++) {
            const created = await uploadImage(
              args.apiBase,
              token,
              product.id,
              parts[i],
              `${product.name} - angle ${i + 1}`,
              i,
            );
            if (created?.id) uploadedIds.push(created.id);
          }
        } catch (uploadErr) {
          for (const newId of uploadedIds) {
            await deleteImageById(args.apiBase, token, product.id, newId).catch(() => {});
          }
          throw uploadErr;
        }
        if (args.replace && previousIds.length > 0) {
          for (const oldId of previousIds) {
            await deleteImageById(args.apiBase, token, product.id, oldId);
          }
        }
      }
      console.log(`  Uploaded ${parts.length} image(s) to #${product.id} ${product.name}`);
    } finally {
      fs.rmSync(tmpDir, { recursive: true, force: true });
    }
  }

  console.log(`Done. Matched: ${matched}, Unmatched: ${unmatched}, Ambiguous: ${ambiguous}, DryRun: ${args.dryRun}`);
  if (ambiguous > 0) {
    process.exitCode = 2;
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  main().catch((err) => {
    console.error(err);
    process.exit(1);
  });
}
