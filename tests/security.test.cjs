// Owner-only data and CORS: Gmail/Calendar/Drive answers and Google connect need the personal key or server token,
// and browsers may call the API only from allowed sites.
const assert = require('node:assert/strict');
const { startServer } = require('./helpers/start-server.cjs');

const KEY = 'k'.repeat(32);

(async () => {
  const srv = await startServer({ JARVIS_PERSONAL_KEY: KEY, GOOGLE_CLIENT_ID: 'cid', GOOGLE_REDIRECT_URI: 'https://example.test/cb', GOOGLE_OAUTH_STATE_SECRET: 's'.repeat(32) });
  const { base, token } = srv;
  const command = (text, headers = {}) => fetch(`${base}/api/command`, { method: 'POST', headers: { 'Content-Type': 'application/json', ...headers }, body: JSON.stringify({ text }) }).then((r) => r.json());
  try {
    // 1. Private Google data is refused without a key, and nothing is read.
    for (const text of ['show my emails', 'what is on my calendar today', 'show my drive files']) {
      const anon = await command(text);
      assert.equal(anon.result.needsPersonalKey, true, text);
      assert.equal(anon.result.executed, false, text);
      const wrong = await command(text, { 'X-Jarvis-Key': 'nope' });
      assert.equal(wrong.result.needsPersonalKey, true, text);
    }
    // With the personal key (or the server token) the request reaches the Google step (not connected in tests).
    assert.notEqual((await command('show my emails', { 'X-Jarvis-Key': KEY })).result.needsPersonalKey, true);
    assert.notEqual((await command('show my emails', { Authorization: `Bearer ${token}` })).result.needsPersonalKey, true);
    // Public tools still work without a key.
    assert.notEqual((await command('what is the time')).result.needsPersonalKey, true);

    // 2. Google connect: a plain link is refused, a stranger gets 401, the owner gets the Google page.
    assert.equal((await fetch(`${base}/api/google/oauth/start?provider=gmail`, { redirect: 'manual' })).status, 405);
    const start = (headers) => fetch(`${base}/api/google/oauth/start`, { method: 'POST', headers: { 'Content-Type': 'application/json', ...headers }, body: JSON.stringify({ provider: 'gmail' }) });
    assert.equal((await start({})).status, 401);
    const ok = await (await start({ 'X-Jarvis-Key': KEY })).json();
    assert.match(ok.url, /^https:\/\/accounts\.google\.com\//);
    assert.equal((await fetch(`${base}/api/google/disconnect`, { method: 'POST', body: '{"provider":"gmail"}' })).status, 401);

    // 3. CORS: only the app's own site by default; other sites get no CORS header.
    const fromApp = await fetch(`${base}/api/health`, { headers: { Origin: 'https://rakesh-1143.github.io' } });
    assert.equal(fromApp.headers.get('access-control-allow-origin'), 'https://rakesh-1143.github.io');
    const fromEvil = await fetch(`${base}/api/health`, { headers: { Origin: 'https://evil.example' } });
    assert.equal(fromEvil.headers.get('access-control-allow-origin'), null);
    assert.equal(fromEvil.headers.get('vary'), 'Origin');
    assert.equal(fromApp.headers.get('cache-control'), 'no-store');
    console.log('security tests passed');
  } catch (e) {
    console.error(srv.log());
    throw e;
  } finally {
    await srv.stop();
  }

  // 4. ALLOWED_ORIGIN takes a comma-separated list.
  const two = await startServer({ ALLOWED_ORIGIN: 'https://a.example, https://b.example/' });
  try {
    const b = await fetch(`${two.base}/api/health`, { headers: { Origin: 'https://b.example' } });
    assert.equal(b.headers.get('access-control-allow-origin'), 'https://b.example');
    const app = await fetch(`${two.base}/api/health`, { headers: { Origin: 'https://rakesh-1143.github.io' } });
    assert.equal(app.headers.get('access-control-allow-origin'), null);
    console.log('CORS list tests passed');
  } finally {
    await two.stop();
  }
})().catch((e) => { console.error(e); process.exit(1); });
