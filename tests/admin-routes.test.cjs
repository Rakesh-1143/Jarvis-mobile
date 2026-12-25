// Every route the Admin dashboard (frontend/admin.js) and DEPLOYMENT.md use, against the real server.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { startServer } = require('./helpers/start-server.cjs');

(async () => {
  const srv = await startServer();
  const { base, token } = srv;
  const auth = { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' };
  const call = async (method, route, body, headers = auth) => {
    const r = await fetch(base + route, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    return { status: r.status, body: await r.json().catch(() => ({})) };
  };
  try {
    // Every /api/... path the admin page calls is now a real route (no more "not available on the server yet").
    const adminJs = fs.readFileSync(path.join(__dirname, '..', 'frontend', 'admin.js'), 'utf8');
    for (const route of new Set(adminJs.match(/\/api\/[a-z/-]+[a-z]/g))) {
      const r = await fetch(base + route, { headers: auth });
      assert.notEqual(r.status, 404, `${route} should exist`); // 405 = exists, other method
    }

    // Protected: nothing without the token.
    for (const route of ['/api/admin/status', '/api/admin/users', '/api/admin/audit-log', '/api/whatsapp/policy']) {
      assert.equal((await call('GET', route, undefined, {})).status, 401, route);
    }
    assert.equal((await call('POST', '/api/admin/feature-flags', {}, { Authorization: 'Bearer wrong' })).status, 401);

    // Status with real feature flags.
    const st = await call('GET', '/api/admin/status');
    assert.equal(st.status, 200);
    assert.deepEqual(st.body.flags, { explicitActionOnly: true, dailyDigest: true, keepAlive: true });
    assert.equal(st.body.status['Keep-alive (24/7)'], true);
    assert.equal(st.body.persistence.auditLog, 'process-memory');

    // Users: add, list, change access, bad input refused.
    assert.equal((await call('POST', '/api/admin/users', { email: 'not-an-email' })).status, 400);
    const added = await call('POST', '/api/admin/users', { email: 'Ravi@Example.com', phone: '+91 98765 43210' });
    assert.equal(added.status, 201);
    assert.deepEqual([added.body.user.id, added.body.user.betaStatus], ['ravi@example.com', 'pending']);
    assert.match(added.body.user.phoneMasked, /^\*+3210$/); // only the last 4 digits are kept
    assert.doesNotMatch(JSON.stringify(added.body), /98765/);
    assert.equal((await call('POST', '/api/admin/users', { email: 'ravi@example.com' })).status, 409);
    assert.equal((await call('PATCH', '/api/admin/users/ravi%40example.com', { betaStatus: 'boss' })).status, 400);
    const patched = await call('PATCH', '/api/admin/users/ravi%40example.com', { betaStatus: 'approved' });
    assert.equal(patched.body.user.betaStatus, 'approved');
    assert.equal((await call('PATCH', '/api/admin/users/nobody%40example.com', { betaStatus: 'approved' })).status, 404);
    assert.equal((await call('GET', '/api/admin/users')).body.users.length, 1);

    // Beta access: public check never creates users; a request stays pending until an admin approves.
    const anon = await call('GET', '/api/beta/access', undefined, { 'X-Kalki-User-Id': 'stranger@example.com' });
    assert.deepEqual(anon.body.entitlement, { active: false });
    // Someone else's record: only whether access is active, never their email or status.
    const peek = await call('GET', '/api/beta/access', undefined, { 'X-Kalki-User-Id': 'ravi@example.com' });
    assert.deepEqual(peek.body.entitlement, { active: true });
    assert.doesNotMatch(JSON.stringify(peek.body), /ravi@example\.com|approved/);
    // The admin (server token) sees the full record.
    const full = await call('GET', '/api/beta/access', undefined, { Authorization: `Bearer ${token}`, 'X-Kalki-User-Id': 'ravi@example.com' });
    assert.deepEqual([full.body.entitlement.email, full.body.entitlement.betaStatus], ['ravi@example.com', 'approved']);
    // A malformed user id in the address is a 400, not a server error.
    assert.equal((await call('PATCH', '/api/admin/users/%E0%A4', { betaStatus: 'approved' })).status, 400);
    assert.equal((await call('GET', '/api/admin/users')).body.users.length, 1);
    const req = await call('POST', '/api/beta/access', { email: 'asha@example.com' }, { 'Content-Type': 'application/json' });
    assert.deepEqual([req.status, req.body.status], [200, 'pending']);
    assert.equal((await call('GET', '/api/entitlements/status', undefined, { 'X-Kalki-User-Id': 'asha@example.com' })).body.entitlement.active, false);
    const ok = await call('POST', '/api/admin/beta-access', { email: 'asha@example.com', status: 'approved' });
    assert.equal(ok.body.entitlement.active, true);
    assert.equal((await call('GET', '/api/beta/access', undefined, { 'X-Kalki-User-Id': 'asha@example.com' })).body.entitlement.active, true);

    // The beta form answers the same for every email, so it can't be used to look up who is approved or suspended.
    const ask = (email) => call('POST', '/api/beta/access', { email }, { 'Content-Type': 'application/json' });
    const [known, unknown] = [await ask('ravi@example.com'), await ask('nobody@example.com')];
    assert.deepEqual(known, unknown);
    assert.deepEqual([known.status, known.body.status], [200, 'pending']);
    assert.equal((await call('GET', '/api/admin/users')).body.users.find((u) => u.id === 'ravi@example.com').betaStatus, 'approved', 'asking again changes nothing');
    await call('POST', '/api/admin/privacy/delete', { userId: 'nobody@example.com' });
    // One address can make only a few requests an hour, so it can't fill the list.
    assert.equal((await ask('a1@example.com')).status, 200);
    assert.equal((await ask('a2@example.com')).status, 200);
    const sixth = await ask('a3@example.com');
    assert.equal(sixth.status, 429);
    assert.match(sixth.body.message, /Try again in \d+ minutes\./);
    assert.equal((await call('GET', '/api/beta/access', undefined, {})).status, 200, 'checking access is not limited');
    for (const userId of ['a1@example.com', 'a2@example.com']) await call('POST', '/api/admin/privacy/delete', { userId });

    // Feature flags really switch things: keep-alive stops, the digest refuses, the safety lock stays on.
    const flags = await call('POST', '/api/admin/feature-flags', { keepAlive: false, dailyDigest: false, explicitActionOnly: false });
    assert.deepEqual(flags.body.flags, { explicitActionOnly: true, dailyDigest: false, keepAlive: false });
    assert.equal((await call('GET', '/api/health', undefined, {})).body.keepAlive.enabled, false);
    assert.equal((await call('POST', '/api/automation/morning-digest', { dryRun: true })).status, 409);
    await call('POST', '/api/admin/feature-flags', { keepAlive: true, dailyDigest: true });
    assert.equal((await call('GET', '/api/health', undefined, {})).body.keepAlive.enabled, true);
    assert.equal((await call('POST', '/api/automation/morning-digest', { dryRun: true })).status, 200);

    // Audit log records what admins did.
    const events = (await call('GET', '/api/admin/audit-log')).body.entries.map((e) => e.event);
    for (const e of ['user.created', 'user.updated', 'beta.requested', 'beta.status_changed', 'flags.updated']) assert.ok(events.includes(e), e);

    // Logout, privacy export/delete, WhatsApp policy and bridge, billing.
    assert.match((await call('POST', '/api/admin/logout-all')).body.message, /JARVIS_API_TOKEN/);
    assert.equal((await call('POST', '/api/admin/logout')).status, 200);
    const exp = await call('GET', '/api/admin/privacy/export');
    assert.equal(exp.body.data.users.length, 2);
    assert.equal((await call('POST', '/api/admin/privacy/delete', {})).status, 400);
    assert.equal((await call('POST', '/api/admin/privacy/delete', { userId: 'nobody@example.com' })).body.deleted, false);
    assert.equal((await call('POST', '/api/admin/privacy/delete', { userId: 'asha@example.com' })).body.deleted, true);
    assert.equal((await call('GET', '/api/admin/privacy/export')).body.data.users.length, 1);
    const pol = await call('GET', '/api/whatsapp/policy');
    assert.deepEqual([pol.body.policy.mode, pol.body.policy.paused], ['manual_draft_only', true]);
    // The bridge's public view says only whether it is on. Names, rules and reply texts are for the admin.
    await call('POST', '/api/whatsapp/bridge/allowlist', { chats: ['Amma'], groups: ['Family'] });
    await call('POST', '/api/whatsapp/bridge/rules', { rules: [{ keyword: 'address', response: 'Flat 12' }] });
    const seen = await call('GET', '/api/whatsapp/bridge/status', undefined, {});
    assert.equal(seen.body.bridge.status, 'not_connected');
    assert.doesNotMatch(JSON.stringify(seen.body), /Amma|Family|address|Flat 12/);
    assert.deepEqual((await call('GET', '/api/whatsapp/bridge/status')).body.bridge.allowlist, { chats: ['Amma'], groups: ['Family'] });
    // A stranger's health checks leave no audit entries; the admin's does.
    const checks = async () => (await call('GET', '/api/whatsapp/bridge/audit')).body.entries.filter((e) => e.event === 'bridge.health_check_requested').length;
    assert.equal((await call('GET', '/api/whatsapp/bridge/health', undefined, {})).body.status, 'not_configured');
    assert.equal(await checks(), 0);
    await call('GET', '/api/whatsapp/bridge/health');
    assert.equal(await checks(), 1);
    assert.equal((await call('POST', '/api/whatsapp/bridge/pair', {})).body.result.code, 'PAIRING_NOT_DEPLOYED');
    assert.equal((await call('POST', '/api/whatsapp/bridge/pair', {}, {})).status, 401);
    assert.equal((await call('GET', '/api/billing/status', undefined, {})).body.billing.checkoutEnabled, false);
    const checkout = await call('POST', '/api/billing/checkout', { provider: 'stripe' }, { 'Content-Type': 'application/json' });
    assert.deepEqual([checkout.status, checkout.body.code], [503, 'BILLING_DISABLED']);

    // The browser may send PATCH (CORS preflight allows it).
    const pre = await fetch(`${base}/api/admin/users/x`, { method: 'OPTIONS', headers: { Origin: 'https://rakesh-1143.github.io' } });
    assert.match(pre.headers.get('access-control-allow-methods'), /PATCH/);
    assert.equal(pre.headers.get('access-control-allow-origin'), 'https://rakesh-1143.github.io');
    // Activation keys (handled before the admin routes) still work.
    assert.match((await call('POST', '/api/admin/activation-keys', {})).body.key, /^JARVIS-/);
    assert.equal((await call('GET', '/api/admin/nothing-here')).status, 404);
    console.log('admin routes tests passed');
  } catch (e) {
    console.error(srv.log());
    throw e;
  } finally {
    await srv.stop();
  }
})().catch((e) => { console.error(e); process.exit(1); });
