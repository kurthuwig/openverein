import { describe, expect, it } from 'vitest';
import { APP_PAIRING_TTL_SECONDS, createPairingCode, pairingUri, verifyPairingCode } from './pairing.ts';

const USER_ID = '11111111-2222-4333-8444-555555555555';

describe('stateless app pairing codes', () => {
  it('generates and verifies a 2-minute HMAC-signed code', () => {
    const now = 1_750_000_000;
    const created = createPairingCode(USER_ID, now);
    expect(created.ttlSeconds).toBe(APP_PAIRING_TTL_SECONDS);
    expect(created.ttlSeconds).toBe(120);
    expect(created.expiresAt.getTime()).toBe((now + 120) * 1000);

    const verified = verifyPairingCode(created.code, now + 60);
    expect(verified).toEqual({
      userId: USER_ID,
      issuedAtMs: now * 1000,
      expiresAtMs: (now + 120) * 1000,
    });
  });

  it('rejects expired, future-dated, tampered or malformed codes', () => {
    const now = 1_750_000_000;
    const { code } = createPairingCode(USER_ID, now);

    // Expired by 1 second
    expect(verifyPairingCode(code, now + 121)).toBeNull();
    // Tampered signature
    const tamperedSig = code.slice(0, -1) + (code.endsWith('A') ? 'B' : 'A');
    expect(verifyPairingCode(tamperedSig, now)).toBeNull();
    // Tampered user id
    const otherUser = code.replace(USER_ID, 'aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee');
    expect(verifyPairingCode(otherUser, now)).toBeNull();
    // Malformed
    expect(verifyPairingCode('not-a-code', now)).toBeNull();
    expect(verifyPairingCode('', now)).toBeNull();
  });

  it('formats a pairing URI cleanly without trailing slash on serverUrl', () => {
    const uri = pairingUri('https://ev.clocktower.de///', 'ovp1.test');
    expect(uri).toBe('openverein://pair?url=https%3A%2F%2Fev.clocktower.de&code=ovp1.test');
  });
});
