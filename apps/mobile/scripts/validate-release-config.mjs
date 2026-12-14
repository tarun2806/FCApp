import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const mobileDir = path.resolve(__dirname, '..');

function fail(msg) {
  console.error(`[validate-release-config] FAIL: ${msg}`);
  process.exitCode = 1;
}

const appJson = JSON.parse(fs.readFileSync(path.join(mobileDir, 'app.json'), 'utf8'));
const expo = appJson.expo || {};
const android = expo.android || {};

if (!expo.name || expo.name !== 'Farmers2Customers') fail(`Invalid expo.name: ${expo.name}`);
if (!expo.slug || expo.slug !== 'farmers2customers') fail(`Invalid expo.slug: ${expo.slug}`);
if (!expo.version || !/^\d+\.\d+\.\d+$/.test(expo.version)) fail(`Invalid expo.version: ${expo.version}`);
if (expo.splash) fail('Deprecated top-level expo.splash found; use expo-splash-screen plugin.');

if (!android.package || !/^[a-z][a-z0-9_]*(\.[a-z0-9_]+)+$/.test(android.package)) {
  fail(`Invalid android.package: ${android.package}`);
}
if (!Number.isInteger(android.versionCode) || android.versionCode < 1) {
  fail(`Invalid android.versionCode: ${android.versionCode}`);
}
if (android.allowBackup !== false) {
  fail('android.allowBackup must be false to prevent token/data backup exposure.');
}

const blocked = new Set(android.blockedPermissions || []);
for (const forbidden of [
  'android.permission.READ_SMS',
  'android.permission.RECEIVE_SMS',
  'android.permission.ACCESS_BACKGROUND_LOCATION',
]) {
  if ((android.permissions || []).includes(forbidden)) {
    fail(`Forbidden permission present in android.permissions: ${forbidden}`);
  }
  if (!blocked.has(forbidden)) {
    fail(`Expected ${forbidden} in android.blockedPermissions`);
  }
}

const assetPaths = [
  expo.icon,
  android.adaptiveIcon?.foregroundImage,
  android.adaptiveIcon?.backgroundImage,
  android.adaptiveIcon?.monochromeImage,
].filter(Boolean);

for (const rel of assetPaths) {
  const full = path.join(mobileDir, rel);
  if (!fs.existsSync(full)) fail(`Missing asset: ${rel}`);
}

const easJson = JSON.parse(fs.readFileSync(path.join(mobileDir, 'eas.json'), 'utf8'));
const prod = easJson.build?.production;
if (!prod) fail('Missing eas.json build.production profile');
if (prod.android?.buildType !== 'app-bundle') fail('eas.json production buildType must be app-bundle');
if (prod.autoIncrement !== true) fail('eas.json production autoIncrement must be true');
const prodApi = prod.env?.EXPO_PUBLIC_API_BASE_URL || '';
if (!prodApi.startsWith('https://') || /localhost|127\.0\.0\.1|10\.0\.2\.2/.test(prodApi)) {
  fail(`Invalid production EXPO_PUBLIC_API_BASE_URL in eas.json: ${prodApi}`);
}
if (easJson.submit?.production?.android?.track !== 'internal' || easJson.submit?.production?.android?.releaseStatus !== 'draft') {
  fail('eas.json submit.production.android must target internal track with draft releaseStatus');
}

const pkg = JSON.parse(fs.readFileSync(path.join(mobileDir, 'package.json'), 'utf8'));
if (pkg.dependencies?.['react-native-maps']) {
  fail('react-native-maps dependency should be removed to avoid Google Maps SDK / API key requirement');
}

if (!process.exitCode) {
  console.log('[validate-release-config] PASS:', {
    package: android.package,
    version: expo.version,
    versionCode: android.versionCode,
    prodApi,
  });
}
