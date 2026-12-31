import { createHmac, timingSafeEqual } from 'node:crypto';
import { deriveKey } from '../crypto.ts';

/** Lifetime of a stateless app-pairing code in seconds (2 minutes). */
export const APP_PAIRING_TTL_SECONDS = 120;
/** Lifetime of a paired native app's personal token in days. */
export const APP_TOKEN_DAYS = 365;

const VERSION = 'ovp1';
const INFO = 'openverein:app-pairing:v1';
const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

function signPairing(userId: string, expSec: number): Buffer {
  return createHmac('sha256', deriveKey(INFO))
    .update(`${INFO}:${userId}:${expSec}`)
    .digest();
}

/**
 * Generates a stateless, HMAC-SHA256-signed pairing code valid for 2 minutes.
 * Nothing is written to the database on generation (no storage DoS vector).
 */
export function createPairingCode(userId: string, nowSec = Math.floor(Date.now() / 1000)) {
  const expSec = nowSec + APP_PAIRING_TTL_SECONDS;
  const sig = signPairing(userId, expSec).toString('base64url');
  return {
    code: `${VERSION}.${userId}.${expSec}.${sig}`,
    expiresAt: new Date(expSec * 1000),
    ttlSeconds: APP_PAIRING_TTL_SECONDS,
  };
}

/** Builds the URI embedded in the QR code, deep link and copy-paste string. */
export function pairingUri(serverUrl: string, code: string) {
  const normalized = serverUrl.replace(/\/+$/, '');
  return `openverein://pair?url=${encodeURIComponent(normalized)}&code=${encodeURIComponent(code)}`;
}

/**
 * Verifies a stateless pairing code in constant time and checks its 2-minute window.
 * Returns null if malformed, tampered, expired, or dated implausibly far in the future.
 */
export function verifyPairingCode(rawCode: string, nowSec = Math.floor(Date.now() / 1000)): { userId: string; issuedAtMs: number; expiresAtMs: number } | null {
  const trimmed = rawCode.trim();
  const parts = trimmed.split('.');
  if (parts.length !== 4) return null;
  const [version, userId, expRaw, sigRaw] = parts as [string, string, string, string];
  if (version !== VERSION || !UUID_RE.test(userId) || !/^\d{10,12}$/.test(expRaw) || !/^[A-Za-z0-9_-]{43}$/.test(sigRaw)) return null;
  const expSec = Number(expRaw);
  // Reject expired codes and codes whose expiry lies beyond the configured TTL (+5s clock tolerance).
  if (!Number.isSafeInteger(expSec) || expSec < nowSec || expSec > nowSec + APP_PAIRING_TTL_SECONDS + 5) return null;
  const expected = signPairing(userId, expSec);
  const actual = Buffer.from(sigRaw, 'base64url');
  if (actual.length !== expected.length || !timingSafeEqual(expected, actual)) return null;
  return {
    userId,
    issuedAtMs: (expSec - APP_PAIRING_TTL_SECONDS) * 1000,
    expiresAtMs: expSec * 1000,
  };
}
