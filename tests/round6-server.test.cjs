'use strict';
// Round 6 (server): very long command text no longer stalls the server, busy routes have a per-address limit, and
// the Google sign-in callback, WhatsApp send and Day Organizer routes are tested end to end on a real server.
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const http = require('node:http');
const { startServer } = require('./helpers/start-server.cjs');
const { createRateLimiter, limitFromEnv, DEFAULT_LIMIT } = require('../backend/rate-limiter');

const KEY = 'k'.repeat(32);
const GOOGLE_ENV = {
  GOOGLE_CLIENT_ID: 'test-client-id.apps.example', GOOGLE_CLIENT_SECRET: 'client-secret-do-not-leak-0123456789',
  GOOGLE_REDIRECT_URI: 'https://example.test/api/google/oauth/callback', GOOGLE_OAUTH_STATE_SECRET: 'state-secret-do-not-leak-0123456789',
  GOOGLE_TOKEN_ENCRYPTION_KEY: 'encryption-key-do-not-leak-0123456789'
};

function limiterUnit() {
  let clock = 0;
  const limiter = createRateLimiter({ limit: 30, windowMs: 60000, maxTracked: 5, now: () => clock });
  const req = (ip, fwd) => ({ headers: fwd ? { 'x-forwarded-for': fwd } : {}, socket: { remoteAddress: ip } });
  for (let i = 0; i < 30; i++) { assert.equal(limiter.take(req('1.1.1.1'), 'command').allowed, true, `request ${i + 1}`); clock += 100; }
  const blocked = limiter.take(req('1.1.1.1'), 'command');
  assert.equal(blocked.allowed, false, 'the 31st request in a minute is refused');
  assert.ok(blocked.retryAfterSeconds >= 1 && blocked.retryAfterSeconds <= 60);
  assert.equal(limiter.take(req('2.2.2.2'), 'command').allowed, true, 'other addresses are not affected');
  assert.equal(limiter.take(req('1.1.1.1'), 'plan').allowed, true, 'each route group has its own allowance');
  // Sliding window: once the oldest request is a minute old, exactly one more is allowed.
  clock = 60000;
  assert.equal(limiter.take(req('1.1.1.1'), 'command').allowed, true, 'recovers when the oldest request leaves the window');
  assert.equal(limiter.take(req('1.1.1.1'), 'command').allowed, false, 'but only by the requests that left');
  clock = 200000;
  assert.equal(limiter.take(req('1.1.1.1'), 'command').allowed, true, 'fully recovered after a quiet minute');
  // Memory stays bounded: many addresses never grow the map past maxTracked.
  for (let i = 0; i < 50; i++) limiter.take(req(`10.0.0.${i}`), 'command');
  assert.ok(limiter.size() <= 5, `tracked ${limiter.size()} addresses`);
  // Same address rules as the wrong-key guard: X-Forwarded-For only counts behind a trusted proxy.
  const proxied = createRateLimiter({ limit: 1, now: () => 0, ipOf: (r) => require('../backend/auth-guard').clientIp(r, true) });
  assert.equal(proxied.take(req('10.0.0.1', '6.6.6.6, 9.9.9.9')).allowed, true);
  assert.equal(proxied.take(req('10.0.0.1', '7.7.7.7, 9.9.9.9')).allowed, false, 'a faked first entry does not dodge the limit');
  assert.equal(proxied.take(req('10.0.0.1', '8.8.8.8')).allowed, true, 'a different real client behind the proxy is separate');
  const direct = createRateLimiter({ limit: 1, now: () => 0, ipOf: (r) => require('../backend/auth-guard').clientIp(r, false) });
  assert.equal(direct.take(req('10.0.0.1', '1.1.1.1')).allowed, true);
  assert.equal(direct.take(req('10.0.0.1', '2.2.2.2')).allowed, false, 'without a trusted proxy the header is ignored');
  assert.equal(limitFromEnv(undefined), DEFAULT_LIMIT);
  assert.equal(limitFromEnv('30'), 30);
  for (const bad of ['0', '-5', 'abc', '1.5', '100000']) assert.equal(limitFromEnv(bad), DEFAULT_LIMIT, bad);
}

/** A stand-in WhatsApp bridge on a free port that records what it receives. */
function fakeBridge() {
  const received = [];
  let fail = false;
  const server = http.createServer((req, res) => {
    let data = '';
    req.on('data', (c) => { data += c; });
    req.on('end', () => {
      received.push({ path: req.url, auth: req.headers.authorization, body: JSON.parse(data || '{}') });
      res.writeHead(fail ? 500 : 200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify(fail ? { message: 'bridge internal detail' } : { ok: true, id: 'msg-1' }));
    });
  });
  return new Promise((resolve) => server.listen(0, '127.0.0.1', () => resolve({
    url: `http://127.0.0.1:${server.address().port}`, received, setFail: (v) => { fail = v; }, close: () => new Promise((r) => server.close(r))
  })));
}

/** A real state from the server's own code, made with the same state secret the test server uses. */
function freshState() {
  Object.assign(process.env, GOOGLE_ENV);
  delete require.cache[require.resolve('../backend/google-oauth')];
  const GOOGLE = require('../backend/google-oauth');
  return new URL(GOOGLE.authorizationUrl('gmail')).searchParams.get('state');
}
function signedWith(secret, payload) {
  const body = Buffer.from(JSON.stringify(payload)).toString('base64url');
  return `${body}.${crypto.createHmac('sha256', secret).update(body).digest('base64url')}`;
}

(async () => {
  limiterUnit();
  const bridge = await fakeBridge();
  // Outside providers still time out fast, but slowly enough for the local fake bridge to answer.
  const srv = await startServer({ JARVIS_PERSONAL_KEY: KEY, RATE_LIMIT_PER_MINUTE: '30', FETCH_TIMEOUT_MS: '1500',
    WPP_BRIDGE_URL: bridge.url, WPP_BRIDGE_TOKEN: 'bridge-token-do-not-leak', ...GOOGLE_ENV });
  const { base, token } = srv;
  const post = (path, body, headers = {}) => fetch(`${base}${path}`, { method: 'POST', headers: { 'Content-Type': 'application/json', ...headers }, body: typeof body === 'string' ? body : JSON.stringify(body) });
  const timed = async (fn) => { const t = Date.now(); const r = await fn(); return { r, ms: Date.now() - t }; };
  try {
    // 1. Text that used to take seconds (measured: 4.6 s and 2.6 s) is cut to 1000 characters first.
    for (const text of ['busy '.repeat(50000), 'whatsapp '.repeat(28000), `please reply ${'busy '.repeat(49000)} draft`]) {
      const { r, ms } = await timed(() => post('/api/command', { text }));
      assert.equal(r.status, 200);
      const result = (await r.json()).result;
      assert.ok(ms < 200, `long command answered in ${ms} ms`);
      assert.equal(result.truncated, true);
      assert.match(result.note, /first 1000 characters/);
    }
    // A normal command is untouched and carries no note.
    const normal = (await (await post('/api/command', { text: 'find restaurants near me' })).json()).result;
    assert.equal(normal.truncated, undefined);
    assert.equal(normal.executed, true);
    // Analysis and plan previews refuse long text (an answer about part of it would be wrong), also when it is an array.
    for (const [path, body] of [['/api/interaction/analyze', { text: 'busy '.repeat(50000) }], ['/api/interaction/analyze', { text: ['busy '.repeat(40000)] }],
      ['/api/intelligence/plan', { text: 'x'.repeat(1001) }], ['/api/interaction/greeting-preview', { profile: { displayName: 'n'.repeat(5000) } }]]) {
      const { r, ms } = await timed(() => post(path, body));
      assert.equal(r.status, 400, path);
      assert.match((await r.json()).message, /Message too long/);
      assert.ok(ms < 200, `${path} answered in ${ms} ms`);
    }
    assert.equal((await post('/api/intelligence/plan', { text: 'x'.repeat(1000) })).status, 200, 'exactly 1000 characters is fine');

    // 2. Per-address limit (30 a minute here): the 31st plan request is refused with JSON and Retry-After.
    // Two plan requests were made above (a refused one counts too), so 28 more reach the limit.
    for (let i = 0; i < 28; i++) assert.equal((await post('/api/intelligence/plan', { text: 'plan my trip' })).status, 200, `plan ${i + 3}`);
    const limited = await post('/api/intelligence/plan', { text: 'plan my trip' });
    assert.equal(limited.status, 429);
    assert.match(limited.headers.get('retry-after'), /^\d+$/);
    const body = await limited.json();
    assert.equal(body.ok, false);
    assert.match(body.message, /Too many requests/);
    // Other route groups and unlimited routes still answer.
    assert.equal((await post('/api/command', { text: 'what is the time' })).status, 200);
    assert.equal((await fetch(`${base}/api/health`)).status, 200);

    // 3. Google sign-in callback: a missing, garbled, tampered or foreign state is refused; nothing secret leaks.
    const callback = (q) => fetch(`${base}/api/google/oauth/callback${q}`);
    const secrets = [...Object.values(GOOGLE_ENV), 'the-auth-code-123', 'access_token', 'refresh_token'];
    const safeError = async (q, status, pattern) => {
      const r = await callback(q);
      assert.equal(r.status, status, q);
      assert.equal(r.headers.get('cache-control'), 'no-store', q);
      const text = await r.text();
      for (const s of secrets) assert.ok(!text.includes(s), `${q} must not show ${s}`);
      assert.match(JSON.parse(text).message, pattern, q);
    };
    await safeError('', 400, /Invalid or expired/);
    await safeError('?code=the-auth-code-123', 400, /Invalid or expired/);
    await safeError('?state=garbage&code=the-auth-code-123', 400, /Invalid or expired/);
    await safeError(`?state=${signedWith('some-other-secret', { provider: 'gmail', nonce: 'n', iat: Date.now() })}&code=the-auth-code-123`, 400, /Invalid or expired/);
    await safeError(`?state=${signedWith(GOOGLE_ENV.GOOGLE_OAUTH_STATE_SECRET, { provider: 'gmail', nonce: 'n', iat: Date.now() - 11 * 60 * 1000 })}&code=the-auth-code-123`, 400, /Invalid or expired/);
    const real = freshState();
    const [body64, sig] = real.split('.');
    const tampered = Buffer.from(JSON.stringify({ ...JSON.parse(Buffer.from(body64, 'base64url')), provider: 'drive' })).toString('base64url');
    await safeError(`?state=${tampered}.${sig}&code=the-auth-code-123`, 400, /Invalid or expired/);
    // A real state with no code is refused, and the state is then used up.
    await safeError(`?state=${encodeURIComponent(real)}`, 400, /code is missing/);
    await safeError(`?state=${encodeURIComponent(real)}&code=the-auth-code-123`, 400, /Invalid or expired/);
    await safeError(`?state=${encodeURIComponent(freshState())}&error=access_denied`, 400, /not completed/);
    // A real state and code, but Google can't be reached: a plain 503, no internals, no token.
    await safeError(`?state=${encodeURIComponent(freshState())}&code=the-auth-code-123`, 503, /could not be completed/);
    assert.ok(!srv.log().includes('the-auth-code-123'), 'the code is not logged');
    assert.equal((await fetch(`${base}/api/google/oauth/start`)).status, 405);
    assert.equal((await post('/api/google/oauth/start', { provider: 'gmail' })).status, 401, 'connecting needs the personal key');

    // 4. WhatsApp send: server token only, plain text fields, then forwarded once to the bridge.
    const send = (b, headers) => post('/api/whatsapp/send', b, headers);
    const admin = { Authorization: `Bearer ${token}` };
    assert.equal((await send({ recipient: 'Ravi', message: 'hi' })).status, 401, 'no token');
    assert.equal((await send({ recipient: 'Ravi', message: 'hi' }, { 'X-Jarvis-Key': KEY })).status, 401, 'the personal key is not enough');
    assert.equal((await send({ recipient: 'Ravi', message: 'hi' }, { Authorization: 'Bearer wrong-token-wrong-token-wrong' })).status, 401);
    for (const bad of [{}, { recipient: 'Ravi' }, { message: 'hi' }, { recipient: '  ', message: 'hi' }, { recipient: { id: 1 }, message: 'hi' },
      { recipient: 'Ravi', message: ['hi'] }, { recipient: 'r'.repeat(101), message: 'hi' }, { recipient: 'Ravi', message: 'm'.repeat(4097) }])
      assert.equal((await send(bad, admin)).status, 400, JSON.stringify(bad).slice(0, 60));
    assert.equal((await send('null', admin)).status, 400);
    assert.equal(bridge.received.length, 0, 'nothing reached the bridge yet');
    const ok = await send({ recipient: ' Ravi ', message: ' see you at 3 ' }, admin);
    assert.equal(ok.status, 200);
    const okText = await ok.text();
    assert.equal(JSON.parse(okText).result.executed, true);
    assert.ok(!okText.includes('bridge-token-do-not-leak'));
    assert.deepEqual(bridge.received.map((x) => [x.path, x.auth, x.body.recipient, x.body.message]),
      [['/send', 'Bearer bridge-token-do-not-leak', 'Ravi', 'see you at 3']]);
    bridge.setFail(true);
    const failed = await send({ recipient: 'Ravi', message: 'hi' }, admin);
    assert.equal(failed.status, 500);
    assert.doesNotMatch(await failed.text(), /bridge internal detail|bridge-token/);

    // 5. Day Organizer: an explicit ask gets the not-connected plan; anything else does nothing.
    const organize = (b, headers) => post('/api/skills/day-organizer', b, headers);
    for (const headers of [{}, { 'X-Jarvis-Key': KEY }]) {
      const r = await organize({ text: 'organize my day' }, headers);
      assert.equal(r.status, 200);
      const result = (await r.json()).result;
      assert.deepEqual([result.skill, result.executed, result.sendsMessages, result.schedules], ['dayOrganizer', false, false, false]);
      assert.match(result.message, /connected/);
    }
    assert.equal((await (await organize({ command: 'plan my day' })).json()).result.skill, 'dayOrganizer', '"command" works like "text"');
    for (const b of [{}, { text: '' }, { text: 'my day' }, { text: 12345 }]) {
      const result = (await (await organize(b)).json()).result;
      assert.deepEqual([result.executed, result.explicitOnly], [false, true], JSON.stringify(b));
    }
    for (const raw of ['null', '[]', '{', '"organize my day"']) assert.equal((await organize(raw)).status, 400, raw);
    assert.equal((await fetch(`${base}/api/skills/day-organizer`)).status, 404, 'GET is not a route');
  } finally {
    await srv.stop();
    await bridge.close();
  }
  console.log('round 6 server tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
