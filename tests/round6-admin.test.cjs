'use strict';
// Round 6 (admin page): the unlock form says why it failed (wrong token, too many tries, server waking or unreachable,
// other status), shows a "waking the server" note after 5 s, gives up after 60 s, and the page's wording matches what
// the code does with the token. frontend/admin.js runs in a sandbox with a fake page, fetch and clock.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const ROOT = path.join(__dirname, '..');
const SRC = fs.readFileSync(path.join(ROOT, 'frontend', 'admin.js'), 'utf8');
const HTML = fs.readFileSync(path.join(ROOT, 'frontend', 'admin.html'), 'utf8');

/** Loads admin.js against fake elements. fetchImpl(url, init) answers each request. Timers run only when told to. */
function load(fetchImpl) {
  const els = new Map();
  const el = (id) => { if (!els.has(id)) els.set(id, { id, textContent: '', innerHTML: '', value: '', hidden: id === 'dashboard', disabled: false }); return els.get(id); };
  const timers = [];
  const calls = [];
  const sandbox = {
    document: { head: { append() {} }, getElementById: el, querySelectorAll: () => [], createElement: () => ({ click() {} }) },
    fetch: (url, init) => { calls.push({ url, init }); return fetchImpl(url, init, calls.length); },
    setTimeout: (fn, ms) => { const t = { fn, ms, done: false }; timers.push(t); return t; },
    clearTimeout: (t) => { if (t) t.done = true; },
    AbortController, console: { warn() {}, error() {}, log() {} }, URL, Blob, location: { href: 'https://example.test/admin.html' },
    confirm: () => true, prompt: () => '', window: { open() {} }
  };
  vm.runInNewContext(SRC, sandbox, { filename: 'admin.js' });
  /** Runs every pending timer of this length (ms) that hasn't been cleared. */
  const fire = (ms) => { for (const t of timers) if (!t.done && t.ms === ms) { t.done = true; t.fn(); } };
  return { el, calls, timers, fire };
}
const reply = (status, body) => Promise.resolve({ status, ok: status >= 200 && status < 300, json: async () => body });
const tick = () => new Promise((r) => setImmediate(r));

async function unlockWith(fetchImpl, token = 'a-server-token') {
  const page = load(fetchImpl);
  page.el('admin-token').value = token;
  const done = page.el('unlock-btn').onclick();
  return { page, done };
}

(async () => {
  // Wrong token (401 and 403): the one case that says access denied. The token is forgotten.
  for (const status of [401, 403]) {
    const { page, done } = await unlockWith(() => reply(status, { ok: false, message: 'Admin access requires the server token.' }));
    await done;
    assert.equal(page.el('auth-message').textContent, 'Access denied. Check the server token.', String(status));
    assert.equal(page.el('dashboard').hidden, true);
    assert.equal(page.calls[0].init.headers.Authorization, 'Bearer a-server-token');
    assert.equal(page.calls[0].init.headers['X-Jarvis-Session'], undefined, 'no session header: the server has no sessions');
  }
  // Too many tries: the server's own message.
  {
    const { page, done } = await unlockWith(() => reply(429, { ok: false, message: 'Too many wrong keys from this address. Try again in 15 minutes.' }));
    await done;
    assert.equal(page.el('auth-message').textContent, 'Too many wrong keys from this address. Try again in 15 minutes.');
    const bare = await unlockWith(() => reply(429, {}));
    await bare.done;
    assert.match(bare.page.el('auth-message').textContent, /Too many tries/);
  }
  // Server waking or down (503/502), and any other status, each say so.
  for (const [status, pattern] of [[503, /waking up or briefly unavailable \(status 503\)/], [502, /status 502/], [500, /answered with status 500/], [404, /answered with status 404/]]) {
    const { page, done } = await unlockWith(() => reply(status, {}));
    await done;
    assert.match(page.el('auth-message').textContent, pattern, String(status));
    assert.doesNotMatch(page.el('auth-message').textContent, /Access denied/);
  }
  // Network failure (no answer, or a sleeping server's page without CORS): can't reach the server.
  {
    const { page, done } = await unlockWith(() => Promise.reject(new TypeError('Failed to fetch')));
    await done;
    assert.match(page.el('auth-message').textContent, /Can’t reach the server/);
    assert.equal(page.el('unlock-btn').disabled, false, 'the button works again');
  }
  // A slow (sleeping) server: "checking", then the waking note after 5 s, then a timeout message after 60 s.
  {
    const { page, done } = await unlockWith((url, init) => new Promise((resolve, reject) => {
      init.signal.addEventListener('abort', () => reject(Object.assign(new Error('aborted'), { name: 'AbortError' })));
    }));
    assert.match(page.el('auth-message').textContent, /Checking the token/);
    assert.equal(page.el('unlock-btn').disabled, true, 'no second unlock while one is waiting');
    assert.ok(page.timers.some((t) => t.ms === 5000) && page.timers.some((t) => t.ms === 60000));
    page.fire(5000);
    assert.match(page.el('auth-message').textContent, /Waking the server/);
    page.fire(60000);
    await done;
    assert.match(page.el('auth-message').textContent, /did not answer within a minute/);
    assert.equal(page.calls.length, 1);
  }
  // The right token: the dashboard opens, the token field is cleared and the note timer is cancelled.
  {
    const { page, done } = await unlockWith((url) => reply(200, url.endsWith('/api/admin/status') ? { status: {}, flags: {} } : {}));
    await done;
    await tick();
    assert.equal(page.el('dashboard').hidden, false);
    assert.equal(page.el('auth-panel').hidden, true);
    assert.equal(page.el('admin-token').value, '');
    assert.equal(page.el('auth-message').textContent, '');
    assert.ok(page.timers.filter((t) => t.ms === 5000).every((t) => t.done), 'the waking note never shows after success');
  }
  // An empty token is not sent.
  {
    const { page, done } = await unlockWith(() => reply(200, {}), '   ');
    await done;
    assert.equal(page.calls.length, 0);
    assert.match(page.el('auth-message').textContent, /required/);
  }

  // The page describes what happens: kept in this tab's memory only, no "protected session".
  assert.doesNotMatch(HTML, /protected session/);
  assert.match(HTML, /only in this tab’s memory/);
  assert.doesNotMatch(SRC, /localStorage|sessionStorage|X-Jarvis-Session/);
  console.log('round 6 admin page tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
