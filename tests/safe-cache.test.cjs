'use strict';
const assert = require('node:assert/strict');
const { createSafeCache, SAFE_TTL_MS } = require('../backend/safe-cache');

(async () => {
  let clock = 1_000_000;
  const cache = createSafeCache({ now: () => clock, maxEntries: 3 });
  let calls = 0;
  const ok = (msg) => async () => { calls++; return { executed: true, message: msg }; };

  // Never cached: weather, Bitcoin, news, email, calendar and unknown tools always ask again.
  for (const tool of ['weather', 'bitcoin', 'techNews', 'email', 'calendar', 'tasks', 'anything']) {
    assert.equal(cache.cacheable(tool), false, tool);
    calls = 0;
    await cache.wrap(tool, 'same question', ok('a'));
    await cache.wrap(tool, 'same question', ok('a'));
    assert.equal(calls, 2, `${tool} must not be cached`);
  }
  assert.deepEqual(Object.keys(SAFE_TTL_MS).sort(), ['currency', 'meaning', 'wikipedia']);

  // Safe tools: the second ask (any case or spacing) is served from the cache until it expires.
  calls = 0;
  assert.equal((await cache.wrap('meaning', 'meaning of happy', ok('glad'))).message, 'glad');
  assert.equal((await cache.wrap('meaning', '  Meaning  of HAPPY ', ok('other'))).message, 'glad');
  assert.equal(calls, 1);
  clock += SAFE_TTL_MS.meaning + 1;
  assert.equal((await cache.wrap('meaning', 'meaning of happy', ok('fresh'))).message, 'fresh');
  assert.equal(calls, 2);

  // Currency expires after 10 minutes.
  calls = 0;
  await cache.wrap('currency', 'convert 100 usd to inr', ok('8300'));
  clock += 9 * 60 * 1000;
  await cache.wrap('currency', 'convert 100 usd to inr', ok('8300'));
  assert.equal(calls, 1);
  clock += 2 * 60 * 1000;
  await cache.wrap('currency', 'convert 100 usd to inr', ok('8310'));
  assert.equal(calls, 2);

  // Failures are not stored.
  calls = 0;
  const fail = async () => { calls++; return { executed: false, unavailable: true, message: 'down' }; };
  await cache.wrap('wikipedia', 'wiki mars', fail);
  await cache.wrap('wikipedia', 'wiki mars', fail);
  assert.equal(calls, 2);
  calls = 0;
  await assert.rejects(cache.wrap('wikipedia', 'wiki venus', async () => { calls++; throw new Error('boom'); }), /boom/);
  await cache.wrap('wikipedia', 'wiki venus', ok('planet'));
  assert.equal(calls, 2);

  // Identical questions asked at the same time share one request.
  calls = 0;
  let release;
  const slow = () => { calls++; return new Promise((r) => { release = () => r({ executed: true, message: 'once' }); }); };
  const both = Promise.all([cache.wrap('wikipedia', 'wiki earth', slow), cache.wrap('wikipedia', 'wiki earth', slow)]);
  await new Promise((r) => setImmediate(r));
  release();
  assert.deepEqual((await both).map((x) => x.message), ['once', 'once']);
  assert.equal(calls, 1);

  // A caller changing its copy does not change the stored answer.
  const first = await cache.wrap('wikipedia', 'wiki earth', ok('x'));
  first.message = 'changed';
  assert.equal((await cache.wrap('wikipedia', 'wiki earth', ok('x'))).message, 'once');

  // Bounded: the least recently used entry is dropped.
  cache.clear();
  for (const w of ['a', 'b', 'c', 'd']) await cache.wrap('meaning', `meaning of ${w}`, ok(w));
  assert.equal(cache.size(), 3);
  calls = 0;
  await cache.wrap('meaning', 'meaning of a', ok('a2'));
  assert.equal(calls, 1, 'oldest entry was dropped');

  console.log('safe-cache tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
