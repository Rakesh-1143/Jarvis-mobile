'use strict';
// Round 6 (web): server calls have a time limit and a "waking the server" note, Maps/Spotify links work without an AI
// key, "note buy milk" is not a price lookup, and the chat box and settings toggles have labels.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const B = require('../frontend/backend-fetch.js');
const R = require('../frontend/command-router.js');
const read = (f) => fs.readFileSync(path.join(__dirname, '..', f), 'utf8');

// Fake timers: run() fires every timer due by `ms`.
function clock() {
  let now = 0, next = 1; const timers = new Map();
  return {
    setTimeout: (fn, ms) => { const id = next++; timers.set(id, { at: now + ms, fn }); return id; },
    clearTimeout: (id) => timers.delete(id),
    advance(ms) { now += ms; for (const [id, t] of [...timers]) if (t.at <= now) { timers.delete(id); t.fn(); } },
    pending: () => timers.size
  };
}
// A fake fetch that answers when told to, and rejects like a browser when its signal aborts.
function slowFetch() {
  const calls = [];
  const fn = (url, opts) => new Promise((resolve, reject) => {
    calls.push({ url, opts, resolve });
    opts.signal.addEventListener('abort', () => reject(Object.assign(new Error('The operation was aborted.'), { name: 'AbortError' })));
  });
  return { fn, calls };
}

(async () => {
  // 1. A quick answer: no note, timers cleared, options passed on with a signal.
  {
    const c = clock(), f = slowFetch(), notes = [];
    const p = B.backendFetch('https://x/api/command', { method: 'POST', body: '{}' }, { fetch: f.fn, ...c, onSlow: (m) => notes.push(m), onDone: () => notes.push('done') });
    await Promise.resolve();
    assert.equal(f.calls.length, 1);
    assert.equal(f.calls[0].opts.method, 'POST');
    assert.ok(f.calls[0].opts.signal, 'a signal is always passed');
    c.advance(1000); f.calls[0].resolve({ ok: true, status: 200 });
    assert.equal((await p).status, 200);
    assert.deepEqual(notes, [], 'no waking note for a quick answer');
    assert.equal(c.pending(), 0, 'both timers are cleared');
  }
  // 2. A slow answer: the note shows after 5 s and goes away when the answer comes.
  {
    const c = clock(), f = slowFetch(), notes = [];
    const p = B.backendFetch('https://x', {}, { fetch: f.fn, ...c, onSlow: (m) => notes.push(m), onDone: () => notes.push('done') });
    await Promise.resolve();
    c.advance(4999); assert.deepEqual(notes, []);
    c.advance(1); assert.deepEqual(notes, ['Waking the server, this can take up to a minute…']);
    c.advance(30000); f.calls[0].resolve({ ok: true });
    await p;
    assert.deepEqual(notes, ['Waking the server, this can take up to a minute…', 'done']);
    assert.equal(c.pending(), 0);
  }
  // 3. No answer in 75 s: aborted, and a TimeoutError with no status (the page then says the server may be waking up).
  {
    const c = clock(), f = slowFetch(), notes = [];
    const p = B.backendFetch('https://x', {}, { fetch: f.fn, ...c, onSlow: (m) => notes.push(m), onDone: () => notes.push('done') });
    await Promise.resolve();
    c.advance(B.TIMEOUT_MS);
    await assert.rejects(p, (e) => e.name === 'TimeoutError' && e.timedOut === true && !e.status);
    assert.equal(f.calls[0].opts.signal.aborted, true);
    assert.deepEqual(notes, ['Waking the server, this can take up to a minute…', 'done']);
    assert.match(R.backendErrorText(Object.assign(new Error('x'), { name: 'TimeoutError' }), 'Nothing was sent.', { navigator: { onLine: true } }), /waking up.*Nothing was sent\.$/);
    assert.equal(B.TIMEOUT_MS, 75000); assert.equal(B.SLOW_AFTER_MS, 5000);
  }
  // 4. A network failure is passed on as it is; the caller's own signal still cancels.
  {
    const c = clock();
    await assert.rejects(B.backendFetch('https://x', {}, { fetch: () => Promise.reject(new TypeError('Failed to fetch')), ...c, onSlow() {} }), /Failed to fetch/);
    assert.equal(c.pending(), 0);
    const f = slowFetch(), own = new AbortController();
    const p = B.backendFetch('https://x', { signal: own.signal }, { fetch: f.fn, ...c, onSlow() {} });
    await Promise.resolve();
    own.abort();
    await assert.rejects(p, { name: 'AbortError' });
  }
  // 5. A throwing note callback never breaks the call.
  {
    const c = clock(), f = slowFetch(), warn = console.warn; console.warn = () => {};
    const p = B.backendFetch('https://x', {}, { fetch: f.fn, ...c, onSlow() { throw new Error('boom'); } });
    await Promise.resolve();
    c.advance(6000); f.calls[0].resolve({ ok: true });
    assert.deepEqual(await p, { ok: true });
    console.warn = warn;
  }

  // The three call sites use it, and both pages load it first (with new ?v= tags).
  const script = read('frontend/script.js');
  assert.match(script, /await \(window\.KalkiBackend \? window\.KalkiBackend\.fetch : fetch\)\(BACKEND_COMMAND_URL/);
  assert.match(read('frontend/personal-connectors.js'), /\(window\.KalkiBackend \? window\.KalkiBackend\.fetch : fetch\)\(COMMAND_URL/);
  const connectors = read('frontend/connectors.js');
  assert.equal((connectors.match(/await fetch\(/g) || []).length, 0, 'connectors.js calls the server only through F()');
  assert.match(connectors, /window\.KalkiBackend\.fetch\(u,o,\{onSlow:wake/);
  const index = read('frontend/index.html'), connectorsPage = read('frontend/connectors.html');
  for (const page of [index, connectorsPage]) {
    assert.ok(page.indexOf('backend-fetch.js') > 0 && page.indexOf('backend-fetch.js') < page.indexOf('personal-connectors.js'), 'loaded before its callers');
    assert.match(page, /personal-connectors\.js\?v=tg-notion-4/);
  }
  assert.match(index, /script\.js\?v=byok-claude-10/); assert.match(index, /command-router\.js\?v=router-8/);
  assert.match(connectorsPage, /connectors\.js\?v=wake-1/);

  // 6. Maps and Spotify links without an AI key.
  const maps = (t) => R.quickLink(t)?.url;
  assert.equal(maps('navigate to MG Road'), 'https://www.google.com/maps/dir/?api=1&destination=MG%20Road');
  assert.equal(maps('directions to Charminar'), 'https://www.google.com/maps/dir/?api=1&destination=Charminar');
  assert.equal(maps('Hey Kalki, navigate to MG Road, Bangalore.'), 'https://www.google.com/maps/dir/?api=1&destination=MG%20Road%2C%20Bangalore');
  assert.equal(maps('show me directions to Hitech City please'), 'https://www.google.com/maps/dir/?api=1&destination=Hitech%20City');
  assert.equal(maps('take me to Tank Bund on google maps'), 'https://www.google.com/maps/dir/?api=1&destination=Tank%20Bund');
  assert.equal(maps('get directions to A&B Cafe'), 'https://www.google.com/maps/dir/?api=1&destination=A%26B%20Cafe', 'the place is encoded');
  assert.equal(maps('play Believer on Spotify'), 'https://open.spotify.com/search/Believer');
  assert.equal(maps('play Naatu Naatu on spotify'), 'https://open.spotify.com/search/Naatu%20Naatu');
  assert.equal(maps('search spotify for lofi beats'), 'https://open.spotify.com/search/lofi%20beats');
  assert.equal(R.quickLink('navigate to MG Road').message, 'Opening directions to MG Road in Google Maps.');
  assert.equal(R.quickLink('play Believer on Spotify').kind, 'spotify');
  for (const t of ['how do I navigate to a folder in linux', 'directions to me', 'play Believer', 'what is spotify', 'navigate to',
    'tell me the way to happiness is kindness and more and more words that make this far too long to be a place name at all ok', ''])
    assert.equal(R.quickLink(t), null, t);
  assert.match(script, /link = window\.KalkiRouter\.quickLink\?\.\(text\)/, 'handleLocalCommand opens the link');
  assert.match(script, /window\.KalkiExtras\?\.addAction\(link\.label, \(\) => openLink\(link\.url\)\)/, 'and leaves a button in case a pop-up was blocked');
  assert.match(script, /if \(!hasPendingFile && !window\.KalkiRouter\.quickLink\?\.\(commandText\) && \(googleIntent/, 'links skip the server');
  assert.ok(script.indexOf('handleLocalCommand(userText)) { finishVoiceTurn(); return; }') < script.indexOf('if (!getApiKey()) {'), 'links come before the AI-key check');

  // 7. "note buy milk" is a note, not a price lookup.
  for (const t of ['note buy milk', 'note: buy milk', 'Note: buy milk', 'take a note buy milk', 'add a note buy cheap rice', 'notes: compare prices', 'Kalki, note down buy milk']) {
    assert.equal(R.isNoteCommand(t), true, t);
    assert.equal(R.detectSkill(t), null, t);
    assert.equal(R.quickLink(t), null, t);
  }
  for (const t of ['what is the price of milk', 'buy a notebook', 'notebook price', 'compare iphone prices'])
    assert.equal(R.isNoteCommand(t), false, t);
  assert.equal(R.detectSkill('notebook price'), 'prices');
  assert.equal(R.detectSkill('create a Notion note saying buy milk'), 'prices', 'Notion notes are handled earlier, by personal-connectors.js');

  // 8. Labels: the chat box, and the settings toggles.
  assert.match(index, /<input id="msg" type="text" aria-label="Message KALKI"/);
  const settings = read('frontend/settings.html');
  for (const id of ['wake-word-toggle', 'followups-toggle', 'greeting-toggle']) {
    const tag = settings.match(new RegExp(`<input[^>]*id="${id}"[^>]*>`));
    assert.ok(tag, id);
    assert.ok(/aria-label="[^"]+"/.test(tag[0]) || new RegExp(`<label[^>]*for="${id}"`).test(settings), `${id} has a label`);
  }
  console.log('round6-web-fixes: ok');
})().catch((error) => { console.error(error); process.exit(1); });
