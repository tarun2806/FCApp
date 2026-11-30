import { existsSync, readFileSync, statSync } from 'node:fs';

/**
 * OTP retrieval for E2E.
 *
 * The dev backend's LoggingOtpSender keeps the last code per destination in
 * memory and does not log the code itself, so tests read it from the backend
 * log file written by the E2E harness (F2C_BACKEND_LOG, default backend.log).
 * Lines look like:  OTP send (dev): destination=+91… code=123456
 *
 * If no log file is configured/present, falls back to a fixed dev code when
 * the backend runs with F2C_DEV_OTP=on (LoggingOtpSender dev mode).
 */

const LOG_PATH = process.env.F2C_BACKEND_LOG || 'backend.log';
const DEV_CODE = process.env.F2C_DEV_OTP || null;

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

/** Byte offset / mtime marker so repeated reads only scan new output. */
export function logMark() {
  try {
    if (!existsSync(LOG_PATH)) return { size: 0, mtimeMs: 0 };
    const st = statSync(LOG_PATH);
    return { size: st.size, mtimeMs: st.mtimeMs };
  } catch {
    return { size: 0, mtimeMs: 0 };
  }
}

function scanSince(mark) {
  try {
    if (!existsSync(LOG_PATH)) return null;
    const st = statSync(LOG_PATH);
    if (st.size <= (mark?.size ?? 0) && st.mtimeMs <= (mark?.mtimeMs ?? 0)) return null;
    const buf = readFileSync(LOG_PATH);
    const text = buf.subarray(mark?.size ?? 0).toString('utf8');
    // newest match wins — take the LAST 6-digit code in the new output
    const matches = [...text.matchAll(/\b(\d{6})\b/g)];
    return matches.length ? matches[matches.length - 1][1] : null;
  } catch {
    return null;
  }
}

/** Poll for the OTP sent after `mark` (default ~15s). */
export async function readOtpSince(mark, timeoutMs = 15_000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    const code = scanSince(mark);
    if (code) return code;
    if (DEV_CODE) return DEV_CODE;
    await sleep(500);
  }
  return null;
}
