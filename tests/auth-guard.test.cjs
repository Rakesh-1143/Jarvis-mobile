'use strict';
// Key guessing is slowed down per address, activation keys work once, and short personal keys are refused.
const assert = require('node:assert/strict');
const { createAuthGuard, clientIp } = require('../backend/auth-guard');
const { startServer } = require('./helpers/start-server.cjs');

const KEY = 'k'.repeat(32);

(async () => {
  // Unit: blocking, the time window, one count per request, and the address Render's proxy added.
  let clock = 0;
  const guard = createAuthGuard({ maxFailures: 3, windowMs: 1000, now: () => clock });
  const req = (ip, fwd) => ({ headers: fwd ? { 'x-forwarded-for': fwd } : {}, socket: { remoteAddress: ip } });
  const r1 = req('1.1.1.1');
  guard.fail(r1); guard.fail(r1);
  assert.equal(guard.blocked(r1), false, 'one request counts once');
  guard.fail(req('1.1.1.1')); guard.fail(req('1.1.1.1'));
  assert.equal(guard.blocked(req('1.1.1.1')), true);
  assert.equal(guard.blocked(req('2.2.2.2')), false, 'other addresses are not affected');
  clock += 1001;
  assert.equal(guard.blocked(req('1.1.1.1')), false, 'the block ends after the window');
  // The same wrong secret counts once per window; different ones each count.
  for (let i = 0; i < 5; i++) guard.fail(req('3.3.3.3'), 'stale');
  assert.equal(guard.blocked(req('3.3.3.3')), false, 'one stale key counts once');
  guard.fail(req('3.3.3.3'), 'guess-1'); guard.fail(req('3.3.3.3'), 'guess-2');
  assert.equal(guard.blocked(req('3.3.3.3')), true);
  assert.equal(clientIp(req('10.0.0.1', '6.6.6.6, 9.9.9.9'), true), '9.9.9.9', 'behind the proxy a faked first entry is ignored');
  assert.equal(clientIp(req('10.0.0.1', '9.9.9.9'), false), '10.0.0.1', 'without a trusted proxy the header is ignored');
  assert.equal(clientIp(req('10.0.0.1'), true), '10.0.0.1');

  // Short personal keys are not accepted.
  process.env.JARVIS_PERSONAL_KEY = 'short-key';
  const quiet = console.error; console.error = () => {};
  delete require.cache[require.resolve('../backend/personal-connectors')];
  const PERSONAL = require('../backend/personal-connectors');
  assert.equal(PERSONAL.keyOk('short-key'), false);
  console.error = quiet;
  delete process.env.JARVIS_PERSONAL_KEY;

  const srv = await startServer({ JARVIS_PERSONAL_KEY: KEY });
  const { base, token } = srv;
  const post = (path, body, headers = {}) => fetch(`${base}${path}`, { method: 'POST', headers: { 'Content-Type': 'application/json', ...headers }, body: JSON.stringify(body) });
  try {
    // Activation keys: made by the admin, used once, then refused.
    const made = await (await post('/api/admin/activation-keys', {}, { Authorization: `Bearer ${token}` })).json();
    assert.match(made.key, /^JARVIS-/);
    const first = await post('/api/access/activate', { email: 'ravi@example.com', key: made.key });
    assert.equal(first.status, 200);
    assert.equal((await first.json()).entitlement.betaStatus, 'approved');
    assert.equal((await post('/api/access/activate', { email: 'other@example.com', key: made.key })).status, 403);
    assert.equal((await post('/api/access/activate', { email: 'bad', key: made.key })).status, 400);
    // A user the admin suspended cannot turn themselves back on with a key, and the key is not used up.
    const admin = { Authorization: `Bearer ${token}` };
    assert.equal((await post('/api/beta/access', { email: 'mallory@example.com' })).status, 200);
    assert.equal((await post('/api/admin/beta-access', { userId: 'mallory@example.com', status: 'revoked' }, admin)).status, 200);
    const second = await (await post('/api/admin/activation-keys', {}, admin)).json();
    assert.equal((await post('/api/access/activate', { email: 'mallory@example.com', key: second.key })).status, 403);
    assert.equal((await post('/api/access/activate', { email: 'sita@example.com', key: second.key })).status, 200);

    // One stale key sent again and again counts once, so the owner is never locked out by an old saved key.
    const emails = (headers) => post('/api/command', { text: 'show my emails' }, headers);
    for (let i = 0; i < 15; i++) assert.equal((await emails({ 'X-Jarvis-Key': 'stale-key' })).status, 200);
    // A public tool doesn't check the key at all, so a wrong key there counts nothing.
    for (let i = 0; i < 15; i++) assert.equal((await post('/api/command', { text: 'what is the time' }, { 'X-Jarvis-Key': `other-${i}` })).status, 200);
    assert.equal((await emails({ 'X-Jarvis-Key': 'one-more-wrong' })).status, 200, 'not blocked yet');
    // Ten different wrong keys from one address (the bad activation key above counted too): wrong guesses get 429...
    for (let i = 0; i < 7; i++) await emails({ 'X-Jarvis-Key': `wrong-${i}` });
    assert.equal((await emails({ 'X-Jarvis-Key': 'wrong-again' })).status, 429);
    // ...but the right personal key and the server token still work, and so do requests without a key.
    const owner = await emails({ 'X-Jarvis-Key': KEY });
    assert.equal(owner.status, 200);
    assert.notEqual((await owner.json()).result.needsPersonalKey, true);
    assert.equal((await fetch(`${base}/api/admin/status`, { headers: { Authorization: `Bearer ${token}` } })).status, 200);
    assert.equal((await post('/api/command', { text: 'what is the time' })).status, 200);
  } finally {
    await srv.stop();
  }
  console.log('auth guard and activation key tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
