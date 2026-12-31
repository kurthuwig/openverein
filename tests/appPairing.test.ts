import { afterAll, beforeEach, describe, expect, it } from 'vitest';
import { reset, setupClub, testApp } from './helpers.ts';

const ctx = await testApp();
afterAll(() => ctx.close());
beforeEach(() => reset(ctx.db));

describe('mobile app pairing flow', () => {
  it('generates a stateless 2-minute pairing code, exchanges it for a revocable token, and disconnects cleanly', async () => {
    const { cookie, me } = await setupClub(ctx.app);

    // 1. Browser session creates a stateless pairing code (nothing stored in personal_token yet)
    const createRes = await ctx.app.inject({
      method: 'POST',
      url: '/api/v1/auth/app-pairing',
      headers: { cookie },
      payload: {},
    });
    expect(createRes.statusCode, createRes.body).toBe(200);
    const created = createRes.json();
    expect(created.ttlSeconds).toBe(120);
    expect(created.code).toMatch(/^ovp1\./);
    expect(created.uri).toContain('openverein://pair?url=');
    expect(created.uri).toContain(encodeURIComponent(created.code));
    expect((await ctx.db.selectFrom('personal_token').selectAll().execute()).length).toBe(0);

    // 2. Native app exchanges the pairing code (without any cookie) for a revocable Bearer token
    const exchangeRes = await ctx.app.inject({
      method: 'POST',
      url: '/api/v1/auth/app-pairing/exchange',
      payload: { code: created.code, deviceName: 'Pixel 9' },
    });
    expect(exchangeRes.statusCode, exchangeRes.body).toBe(200);
    const exchanged = exchangeRes.json();
    expect(exchanged.token).toMatch(/^ov_pat_/);
    expect(exchanged.me.id).toBe(me.id);
    expect(exchanged.me.organization.name).toBe(me.organization.name);

    // 3. Bearer token can read /auth/me, /members, and /members/exit-rules
    const authHeader = { authorization: `Bearer ${exchanged.token}` };
    const meRes = await ctx.app.inject({ url: '/api/v1/auth/me', headers: authHeader });
    expect(meRes.statusCode).toBe(200);
    expect(meRes.json().email).toBe('erika@example.org');

    const rulesRes = await ctx.app.inject({ url: '/api/v1/members/exit-rules', headers: authHeader });
    expect(rulesRes.statusCode).toBe(200);
    expect(rulesRes.json()).toMatchObject({ noticeWeeks: expect.any(Number), exitAt: expect.any(String), fiscalStartMonth: expect.any(Number) });

    // 4. Bearer token cannot mint new pairing codes (browser session required)
    const nestedPair = await ctx.app.inject({
      method: 'POST',
      url: '/api/v1/auth/app-pairing',
      headers: authHeader,
      payload: {},
    });
    expect(nestedPair.statusCode).toBe(403);

    // 5. App can disconnect (revoke its own token)
    const disconnectRes = await ctx.app.inject({
      method: 'POST',
      url: '/api/v1/auth/app-pairing/disconnect',
      headers: authHeader,
      payload: {},
    });
    expect(disconnectRes.statusCode).toBe(204);

    // 6. Token no longer works after disconnect
    const afterRevoke = await ctx.app.inject({ url: '/api/v1/auth/me', headers: authHeader });
    expect(afterRevoke.statusCode).toBe(401);
  });

  it('rejects invalid pairing codes and codes invalidated by password change', async () => {
    const { cookie } = await setupClub(ctx.app);

    const bad = await ctx.app.inject({
      method: 'POST',
      url: '/api/v1/auth/app-pairing/exchange',
      payload: { code: 'ovp1.11111111-2222-4333-8444-555555555555.9999999999.AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA', deviceName: 'Test' },
    });
    expect(bad.statusCode).toBe(401);

    const created = (await ctx.app.inject({ method: 'POST', url: '/api/v1/auth/app-pairing', headers: { cookie }, payload: {} })).json();
    // Simulate password change right after code generation
    await ctx.db.updateTable('app_user').set({ password_changed_at: new Date(Date.now() + 1000) }).execute();

    const stale = await ctx.app.inject({
      method: 'POST',
      url: '/api/v1/auth/app-pairing/exchange',
      payload: { code: created.code, deviceName: 'Test' },
    });
    expect(stale.statusCode).toBe(401);
  });
});
