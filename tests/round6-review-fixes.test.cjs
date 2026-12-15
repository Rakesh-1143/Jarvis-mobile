'use strict';
// Round 6 review fixes: the rate limit counts an IPv6 /64 as one caller and never sweeps every address per request,
// command length ignores surrounding spaces, the shared "waking" note stays while any slow call waits, a caller's abort
// listener is removed, and Maps / note shortcuts no longer catch ordinary chat.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { createRateLimiter, addressKey } = require('../backend/rate-limiter');
const B = require('../frontend/backend-fetch.js');
const R = require('../frontend/command-router.js');
const read = (f) => fs.readFileSync(path.join(__dirname, '..', f), 'utf8');

(async () => {
  // 1. Address keys: IPv4 as is (also v4-mapped), IPv6 by its /64.
  assert.equal(addressKey('1.2.3.4'), '1.2.3.4');
  assert.equal(addressKey('::ffff:1.2.3.4'), '1.2.3.4');
  assert.equal(addressKey('2001:db8:1:2:3:4:5:6'), '2001:db8:1:2::/64');
  assert.equal(addressKey('2001:DB8:0001:0002::9'), '2001:db8:1:2::/64');
  assert.equal(addressKey('2001:db8::1'), '2001:db8:0:0::/64');
  assert.equal(addressKey('fe80::1%eth0'), 'fe80:0:0:0::/64');
  assert.equal(addressKey(undefined), 'unknown');

  // 2. One /64 shares one allowance; another /64 has its own.
  const req = (ip) => ({ headers: {}, socket: { remoteAddress: ip } });
  const six = createRateLimiter({ limit: 2, now: () => 0 });
  assert.equal(six.take(req('2001:db8:1:2::1')).allowed, true);
  assert.equal(six.take(req('2001:db8:1:2::2')).allowed, true);
  assert.equal(six.take(req('2001:db8:1:2:ffff::3')).allowed, false, 'a new address in the same /64 does not get a new allowance');
  assert.equal(six.take(req('2001:db8:1:3::1')).allowed, true);

  // 3. Over the cap only the least recently seen address goes, and the most recent caller keeps its count.
  let swept = 0;
  const capped = createRateLimiter({ limit: 1, maxTracked: 3, now: () => 0, ipOf: (r) => { swept += 1; return r.ip; } });
  for (let i = 0; i < 1000; i++) capped.take({ ip: `10.0.${i >> 8}.${i & 255}` }, 'command');
  assert.ok(capped.size() <= 3, `tracked ${capped.size()}`);
  assert.equal(capped.take({ ip: '10.0.3.231' }, 'command').allowed, false, 'the newest address is still counted');
  assert.equal(swept, 1001);
  const limiterSource = read('backend/rate-limiter.js');
  assert.doesNotMatch(limiterSource, /hits\.size > maxTracked\) sweep\(t\)/, 'no full sweep per request over the cap');

  // 4. Spaces around a command never make it "too long".
  const server = read('backend/server.js');
  assert.match(server, /const raw = String\(body\.text \|\| ''\)\.trim\(\);/);

  // 5. Waking note: a call that answers first does not hide the note while another still waits.
  const removed = [];
  const box = { textContent: B.WAKING, remove() { removed.push('box'); } };
  const prevExtras = globalThis.KalkiExtras, prevDoc = globalThis.document;
  globalThis.KalkiExtras = { toast() {} };
  globalThis.document = { querySelector: () => box };
  const timers = [];
  const hooks = { setTimeout: (fn) => { timers.push(fn); return timers.length; }, clearTimeout() {}, slowAfterMs: 1, timeoutMs: 999999 };
  const answers = [];
  const fakeFetch = () => new Promise((resolve) => answers.push(resolve));
  const a = B.backendFetch('https://x/a', {}, { ...hooks, fetch: fakeFetch });
  const b = B.backendFetch('https://x/b', {}, { ...hooks, fetch: fakeFetch });
  await new Promise((r) => setImmediate(r));
  timers.forEach((fn, i) => { if (i % 2 === 0) fn(); }); // both slow timers fire (index 0 and 2), not the stop timers
  answers[0]({ ok: true }); await a;
  assert.deepEqual(removed, [], 'note stays while the second call waits');
  answers[1]({ ok: true }); await b;
  assert.deepEqual(removed, ['box'], 'note goes when the last slow call ends');
  globalThis.KalkiExtras = prevExtras; globalThis.document = prevDoc;

  // 6. A caller's long-lived signal is left without our listener once the call ends.
  const own = new AbortController();
  let added = 0, dropped = 0;
  const sig = own.signal, add = sig.addEventListener.bind(sig), del = sig.removeEventListener.bind(sig);
  sig.addEventListener = (...args) => { added += 1; return add(...args); };
  sig.removeEventListener = (...args) => { dropped += 1; return del(...args); };
  await B.backendFetch('https://x', { signal: sig }, { fetch: async () => ({ ok: true }), onSlow() {}, setTimeout: () => 0, clearTimeout() {} });
  assert.equal(added, 1); assert.equal(dropped, 1);

  // 7. Maps only for clear directions; chat stays chat.
  for (const t of ['way to go', 'the way to lose weight', 'directions for use of paracetamol', 'take me for a walk', 'route for the marathon'])
    assert.equal(R.quickLink(t), null, t);
  assert.equal(R.quickLink('show me the way to Charminar')?.target, 'Charminar');
  assert.equal(R.quickLink('route to Hitech City')?.target, 'Hitech City');

  // 8. "note 13 pro price" is a phone, not a note; notes still work.
  assert.equal(R.isNoteCommand('note 13 pro price'), false);
  assert.equal(R.detectSkill('note 13 pro price'), 'prices');
  for (const t of ['note buy milk', 'note: buy milk', 'note down: buy milk', 'note down 2 eggs']) assert.equal(R.isNoteCommand(t), true, t);

  console.log('round6-review-fixes: ok');
})().catch((error) => { console.error(error); process.exit(1); });
