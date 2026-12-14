#!/usr/bin/env node

/**
 * Runs one deterministic, cost-balanced slice of the backend test suite.
 *
 * Usage (from backend/):
 *   node scripts/run-test-shard.mjs 1 6
 *   node scripts/run-test-shard.mjs 1 6 --plan
 *
 * Known classes use measured CI execution times (seconds, from GitHub Actions
 * ubuntu-latest run 49327290855) so longest-processing-time-first (LPT)
 * sharding balances actual wall-clock duration across all 6 runners instead
 * of treating 12s and 54s Testcontainers classes identically. Newly added
 * classes automatically receive heuristic fallback weights by kind.
 */

import { readdirSync, readFileSync } from "node:fs";
import { join, relative, basename } from "node:path";
import { spawnSync } from "node:child_process";

/** Measured Surefire class durations (seconds) on GitHub Actions ubuntu-latest. */
const MEASURED_SECONDS = {
  "com.farmers2customers.DeliveryZoneIntegrationTest": 54,
  "com.farmers2customers.OrderLifecycleIntegrationTest": 50,
  "com.farmers2customers.auth.RefreshReplayDurabilityIntegrationTest": 50,
  "com.farmers2customers.ServiceAreaDiscoveryIntegrationTest": 50,
  "com.farmers2customers.GuestCartIntegrationTest": 48,
  "com.farmers2customers.PaymentDeliveryIntegrationTest": 46,
  "com.farmers2customers.order.EmailVerificationFeedbackIntegrationTest": 46,
  "com.farmers2customers.RefreshCheckoutConcurrencyIntegrationTest": 45,
  "com.farmers2customers.ConcurrencyIntegrationTest": 44,
  "com.farmers2customers.OutletOperatingStatusIntegrationTest": 43,
  "com.farmers2customers.AuthSecurityIntegrationTest": 43,
  "com.farmers2customers.GeoApiIntegrationTest": 42,
  "com.farmers2customers.DatabaseSchemaMigrationTest": 42,
  "com.farmers2customers.CataloguePricingIntegrationTest": 41,
  "com.farmers2customers.AddressCoordinateValidationIntegrationTest": 41,
  "com.farmers2customers.OutletRbacStaffIsolationIntegrationTest": 40,
  "com.farmers2customers.InventorySchedulerAuditIntegrationTest": 38,
  "com.farmers2customers.user.AccountDeletionIntegrationTest": 36,
  "com.farmers2customers.AddressDedupIntegrationTest": 26,
  "com.farmers2customers.CouponsNotificationsSupportAnalyticsIntegrationTest": 25,
  "com.farmers2customers.auth.AuthFlowIntegrationTest": 24,
  "com.farmers2customers.CartMigrationInventoryWishlistIntegrationTest": 24,
  "com.farmers2customers.StoreLocationIntegrationTest": 22,
  "com.farmers2customers.CustomerDiscoveryCatalogIntegrationTest": 20,
  "com.farmers2customers.OtpRateLimitTest": 16,
  "com.farmers2customers.OutletStatusDiscoveryIntegrationTest": 16,
  "com.farmers2customers.McpSecurityIntegrationTest": 15,
  "com.farmers2customers.StaffMfaIntegrationTest": 14,
  "com.farmers2customers.OutboxRelayIntegrationTest": 14,
  "com.farmers2customers.StaffMfaMandatoryBootstrapIntegrationTest": 13,
  "com.farmers2customers.auth.EmailOtpDisabledIntegrationTest": 12,
  "com.farmers2customers.geo.service.RoadIsochroneServiceTest": 1,
  "com.farmers2customers.common.event.DomainEventsTest": 1,
  "com.farmers2customers.common.security.RedisRateLimiterTest": 1,
  "com.farmers2customers.catalog.service.S3ImageStorageServiceTest": 1,
  "com.farmers2customers.geo.service.GeoServiceTest": 1,
  "com.farmers2customers.auth.service.Msg91OtpSenderTest": 1,
  "com.farmers2customers.mcp.McpServerServiceTest": 1,
  "com.farmers2customers.common.security.RateLimitFilterTest": 1,
  "com.farmers2customers.catalog.service.ProductMetadataDefaultsTest": 1,
  "com.farmers2customers.common.security.LocalRateLimiterTest": 1
};

const args = process.argv.slice(2);
const planOnly = args.includes("--plan");
const numericArgs = args.filter((arg) => arg !== "--plan");
const shardIndex = Number(numericArgs[0]);
const shardCount = Number(numericArgs[1]);

if (!Number.isInteger(shardIndex) || !Number.isInteger(shardCount)
    || shardCount < 1 || shardIndex < 1 || shardIndex > shardCount) {
  console.error("Usage: node scripts/run-test-shard.mjs <shard-index> <shard-count> [--plan]");
  process.exit(2);
}

const testRoot = join(process.cwd(), "src", "test", "java");

function walk(directory) {
  return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const fullPath = join(directory, entry.name);
    return entry.isDirectory() ? walk(fullPath) : [fullPath];
  });
}

function isSurefireTestSource(path) {
  const name = basename(path);
  return name.startsWith("Test")
    || name.endsWith("Test.java")
    || name.endsWith("Tests.java")
    || name.endsWith("TestCase.java");
}

const files = walk(testRoot).filter(isSurefireTestSource).sort();
if (files.length === 0) {
  console.error(`No Surefire test sources found under ${testRoot}`);
  process.exit(2);
}

const tests = files.map((file) => {
  const source = readFileSync(file, "utf8");
  const packageName = source.match(/^\s*package\s+([\w.]+)\s*;/m)?.[1];
  if (!packageName) {
    throw new Error(`Cannot determine package for test source: ${relative(process.cwd(), file)}`);
  }

  const className = basename(file, ".java");
  const selector = `${packageName}.${className}`;
  const testcontainers = /@Testcontainers\b|\bMySQLContainer\b/.test(source);
  const springBoot = /@SpringBootTest\b/.test(source);
  const weight = MEASURED_SECONDS[selector] ?? (testcontainers ? 35 : springBoot ? 15 : 1);

  return {
    file,
    selector,
    weight,
    kind: testcontainers ? "Testcontainers" : springBoot ? "Spring context" : "unit"
  };
});

const selectors = new Set();
for (const test of tests) {
  if (selectors.has(test.selector)) {
    throw new Error(`Duplicate test selector detected: ${test.selector}`);
  }
  selectors.add(test.selector);
}

// Longest-processing-time-first assignment, stable across identical source trees.
const ordered = [...tests].sort((a, b) =>
  b.weight - a.weight || a.selector.localeCompare(b.selector)
);
const shards = Array.from({ length: shardCount }, (_, index) => ({
  index: index + 1,
  weight: 0,
  tests: []
}));

for (const test of ordered) {
  const target = shards.reduce((best, candidate) => {
    if (candidate.weight !== best.weight) {
      return candidate.weight < best.weight ? candidate : best;
    }
    if (candidate.tests.length !== best.tests.length) {
      return candidate.tests.length < best.tests.length ? candidate : best;
    }
    return candidate.index < best.index ? candidate : best;
  });
  target.tests.push(test);
  target.weight += test.weight;
}

console.log(`Discovered ${tests.length} backend test classes across ${shardCount} shard(s).`);
if (planOnly) {
  for (const shard of shards) {
    console.log(`\nShard ${shard.index}: estimated ${shard.weight}s, ${shard.tests.length} class(es)`);
    for (const test of shard.tests) {
      console.log(`  [${test.kind}, ${test.weight}s] ${test.selector}`);
    }
  }
  process.exit(0);
}

const selected = shards[shardIndex - 1];
if (selected.tests.length === 0) {
  console.log(`Shard ${shardIndex} has no tests; skipping.`);
  process.exit(0);
}

console.log(`\nRunning shard ${shardIndex}/${shardCount}: estimated ${selected.weight}s`);
for (const test of selected.tests) {
  console.log(`  [${test.kind}, ${test.weight}s] ${test.selector}`);
}

const testSelector = selected.tests.map((test) => test.selector).join(",");
const result = spawnSync("mvn", ["-B", `-Dtest=${testSelector}`, "test"], {
  cwd: process.cwd(),
  stdio: "inherit"
});

if (result.error) {
  console.error("Unable to start Maven:", result.error.message);
  process.exit(1);
}
process.exit(result.status ?? 1);
