#!/usr/bin/env node

/**
 * Runs one deterministic, cost-balanced slice of the backend test suite.
 *
 * Usage (from backend/):
 *   node scripts/run-test-shard.mjs 1 6
 *   node scripts/run-test-shard.mjs 1 6 --plan
 *
 * Testcontainers classes receive the highest estimated weight because each
 * integration-test class starts an isolated MySQL container. Spring context
 * tests without Testcontainers are weighted next; plain unit tests are light.
 * The longest-processing-time-first assignment balances these weights across
 * independent CI runners without sharing databases or test JVMs.
 */

import { readdirSync, readFileSync } from "node:fs";
import { join, relative, basename } from "node:path";
import { spawnSync } from "node:child_process";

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
  const testcontainers = /@Testcontainers\b|\bMySQLContainer\b/.test(source);
  const springBoot = /@SpringBootTest\b/.test(source);
  const weight = testcontainers ? 100 : springBoot ? 25 : 1;

  return {
    file,
    selector: `${packageName}.${className}`,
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
    console.log(`\nShard ${shard.index}: estimated weight ${shard.weight}, ${shard.tests.length} class(es)`);
    for (const test of shard.tests) {
      console.log(`  [${test.kind}] ${test.selector}`);
    }
  }
  process.exit(0);
}

const selected = shards[shardIndex - 1];
if (selected.tests.length === 0) {
  console.log(`Shard ${shardIndex} has no tests; skipping.`);
  process.exit(0);
}

console.log(`\nRunning shard ${shardIndex}/${shardCount}: estimated weight ${selected.weight}`);
for (const test of selected.tests) {
  console.log(`  [${test.kind}] ${test.selector}`);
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
