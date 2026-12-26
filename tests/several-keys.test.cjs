'use strict';
// Several saved AI keys on the chat page: the last one saved is used first, and when it fails the next one answers.
// Every AI is pretended here: no network and no real key.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const KEYS = { Gemini: 'AIza-not-a-real-key-000000000', Claude: 'sk-ant-not-a-real-key-0000000', OpenRouter: 'sk-or-not-a-real-key-00000000' };
const OFFLINE = "You’re offline. Check your connection and try again.";
const source = fs.readFileSync(path.join(__dirname, '..', 'frontend', 'gemini-chat.js'), 'utf8');

/** The page's AI helper with its own storage and clock. does[ai] is what that AI does: words, an HTTP status, "silent" or "blocked". */
function page(does, saved = {}) {
  const store = new Map(Object.entries(saved)), asked = [], toasts = [], waits = [];
  const clock = { now: 1_000_000 };
  class PageDate extends Date { static now() { return clock.now; } }
  const window = {
    localStorage: { getItem: (k) => store.get(k) ?? null, setItem: (k, v) => store.set(k, String(v)), removeItem: (k) => store.delete(k) },
    navigator: { onLine: true },
    KalkiExtras: { toast: (text) => toasts.push(text) }
  };
  window.fetch = async (url, { headers, body, signal }) => {
    const ai = url.includes('openrouter.ai') ? 'OpenRouter' : url.includes('anthropic.com') ? 'Claude' : 'Gemini';
    const sent = [headers['x-goog-api-key'], headers['x-api-key'], (headers.Authorization || '').replace('Bearer ', '')].filter(Boolean);
    assert.deepEqual(sent, [KEYS[ai]], 'a key goes to its own AI only');
    asked.push(ai);
    const what = does[ai];
    if (what === 'blocked') throw new TypeError('Failed to fetch');
    if (what === 'silent') return new Promise((_, fail) => signal.addEventListener('abort', () => fail(new Error('aborted'))));
    if (typeof what === 'number') return { ok: false, status: what, json: async () => ({ error: { message: 'no' } }) };
    const reply = ai === 'OpenRouter' ? { choices: [{ message: { content: what } }] } : ai === 'Claude' ? { content: [{ type: 'text', text: what }] } : { candidates: [{ content: { parts: [{ text: what }] } }] };
    return { ok: true, status: 200, json: async () => reply };
  };
  const setTimeout_ = (run, ms) => { waits.push(ms); return setTimeout(run, 0); }; // nobody waits in a test
  vm.runInNewContext(source, { window, navigator: window.navigator, Date: PageDate, AbortController, setTimeout: setTimeout_, clearTimeout, console });
  const ai = window.KalkiGemini;
  const ask = (more = {}) => ai.ask({ apiKey: window.localStorage.getItem('jarvis_api_key'), contents: [{ role: 'user', parts: [{ text: 'Hi' }] }], system: 's', ...more });
  return { ai, ask, asked, toasts, waits, store, window, clock, take: () => asked.splice(0) };
}

/** A page where these keys were pasted one after the other. */
function pasted(does, ...ais) {
  const p = page(does);
  for (const ai of ais) p.ai.saveKey(KEYS[ai]);
  return p;
}
const plain = (value) => JSON.parse(JSON.stringify(value)); // objects from the page's own world

(async () => {
  // ---- Saving ----
  let p = pasted({}, 'Gemini', 'Claude', 'OpenRouter');
  assert.equal(p.store.get('jarvis_api_key'), KEYS.OpenRouter, 'the last one pasted is used first');
  assert.deepEqual(Object.entries(plain(p.ai.savedKeys())), [['OpenRouter', KEYS.OpenRouter], ['Gemini', KEYS.Gemini], ['Claude', KEYS.Claude]]);
  assert.equal(p.ai.sparesText(), ' If it fails, your Gemini or Claude key answers.');
  p.ai.clearKeys();
  assert.equal(p.store.size, 0, 'Clear saved keys leaves nothing behind');
  p = page({}, { jarvis_api_key: KEYS.Gemini }); // saved before several keys could be kept
  assert.equal(p.ai.sparesText(), '');
  p.ai.saveKey(KEYS.OpenRouter);
  assert.deepEqual(Object.keys(plain(p.ai.savedKeys())), ['OpenRouter', 'Gemini']);
  p = page({}, { jarvis_ai_keys: JSON.stringify(KEYS) }); // the app removed the key in use (Jarvis setup, Remove AI key)
  assert.equal(p.store.size, 0, 'then the others go too, as soon as the page opens');
  for (const broken of ['not json', '[]', '5', 'null', '{"Gemini":5}']) {
    p = page({}, { jarvis_api_key: KEYS.Claude, jarvis_ai_keys: broken });
    assert.deepEqual(plain(p.ai.savedKeys()), { Claude: KEYS.Claude }, broken);
  }

  // ---- Several keys pasted together ----
  const three = [{ ai: 'Gemini', key: KEYS.Gemini }, { ai: 'Claude', key: KEYS.Claude }, { ai: 'OpenRouter', key: KEYS.OpenRouter }];
  for (const text of [`${KEYS.OpenRouter}\n${KEYS.Gemini}\n${KEYS.Claude}`, `Claude: ${KEYS.Claude}, Gemini: ${KEYS.Gemini}. OpenRouter "${KEYS.OpenRouter}".`, KEYS.Claude + KEYS.OpenRouter + KEYS.Gemini])
    assert.deepEqual(plain(p.ai.keysIn(text)), { keys: three, elsewhere: [] }, text);
  assert.deepEqual(plain(p.ai.keysIn(`${KEYS.Gemini} gsk_${'a1'.repeat(20)}`)), { keys: [three[0]], elsewhere: ['Groq'] }, 'this page has no Groq');
  assert.deepEqual(plain(p.ai.keysIn(`sk-ant-admin01-${'a'.repeat(30)} my notes AIzaShort`)), { keys: [], elsewhere: [] }, 'an admin key or a cut-off key is no key');

  p = page({});
  const said = [];
  assert.equal(p.ai.saveSeveral(KEYS.Claude, (...x) => said.push(x)), false, 'a single key is checked and saved the usual way');
  assert.equal(p.store.size, 0);
  assert.equal(p.ai.saveSeveral(`${KEYS.OpenRouter} gsk_${'a1'.repeat(20)} ${KEYS.Gemini}`, (...x) => said.push(x)), true);
  assert.equal(p.store.get('jarvis_api_key'), KEYS.Gemini, 'Gemini is asked first');
  assert.deepEqual(plain(p.ai.savedKeys()), { Gemini: KEYS.Gemini, OpenRouter: KEYS.OpenRouter });
  assert.deepEqual(said, [["Saved locally: Gemini, OpenRouter · format looks plausible only; nobody has verified the keys. If it fails, your OpenRouter key answers. This chat can't use Groq keys: paste them in Jarvis setup in the Android app.", 'saved']]);

  // ---- Every failure moves to the next key, and the next message goes straight to the one that works ----
  for (const failure of [401, 402, 403, 404, 429, 500, 503, 'silent', 'blocked', '']) {
    p = pasted({ OpenRouter: failure, Gemini: 'Gemini here.', Claude: 'never' }, 'Claude', 'Gemini', 'OpenRouter');
    assert.equal(await p.ask(), 'Gemini here.', String(failure));
    assert.equal(p.take().pop(), 'Gemini', String(failure));
    const toFix = [401, 402, 403, 404].includes(failure); // a limit, a busy or a silent AI passes by itself: nothing is said
    assert.equal(p.toasts.length, toFix ? 1 : 0, String(failure));
    if (toFix) assert.match(p.toasts[0], /^Gemini answered, because OpenRouter didn’t\. \S/);
    assert.equal(await p.ask(), 'Gemini here.');
    assert.deepEqual(p.take(), ['Gemini'], 'nobody waits for the broken one again');
    assert.equal(p.toasts.length, toFix ? 1 : 0, 'said once, not at every message');
  }
  p.clock.now += 3 * 60 * 1000; // a few minutes later the key in use is asked first again
  assert.equal(await p.ask(), 'Gemini here.');
  assert.equal(p.take()[0], 'OpenRouter');

  p = pasted({ OpenRouter: 401, Gemini: 429, Claude: 'Claude here.' }, 'Claude', 'Gemini', 'OpenRouter');
  assert.equal(await p.ask(), 'Claude here.');
  assert.deepEqual([...new Set(p.take())], ['OpenRouter', 'Gemini', 'Claude'], 'every saved key is tried');

  // ---- Nothing answers: the key in use is named first ----
  p = pasted({ OpenRouter: 401, Gemini: 401, Claude: 401 }, 'Claude', 'Gemini', 'OpenRouter');
  await assert.rejects(p.ask(), { message: 'Your OpenRouter key isn\'t working. Paste a new key in Settings. Your Gemini and Claude keys didn’t answer either.' });
  p.take();
  await assert.rejects(p.ask());
  assert.equal(p.take()[0], 'OpenRouter', 'no key is known to work, so the order stays');
  p = pasted({ OpenRouter: 401 }, 'OpenRouter');
  await assert.rejects(p.ask(), { message: "Your OpenRouter key isn't working. Paste a new key in Settings." });

  // ---- No connection: no other key is tried ----
  p = pasted({ OpenRouter: 'blocked', Gemini: 'never' }, 'Gemini', 'OpenRouter');
  p.window.navigator.onLine = false;
  await assert.rejects(p.ask(), { message: OFFLINE });
  assert.deepEqual(p.take(), ['OpenRouter']);
  p = pasted({ OpenRouter: 'blocked', Gemini: 'blocked', Claude: 'never' }, 'Claude', 'Gemini', 'OpenRouter');
  await assert.rejects(p.ask(), { message: OFFLINE });
  assert.deepEqual(p.take(), ['OpenRouter', 'Gemini'], 'two that can’t be reached: it is the connection');
  p = pasted({ OpenRouter: 'blocked', Gemini: 'Gemini here.' }, 'Gemini', 'OpenRouter'); // only OpenRouter is blocked on this network
  assert.equal(await p.ask(), 'Gemini here.');
  assert.deepEqual(p.toasts, []);
  p = pasted({ OpenRouter: 'blocked', Gemini: 401 }, 'Gemini', 'OpenRouter');
  await assert.rejects(p.ask(), { message: 'OpenRouter couldn’t be reached. Your Gemini key didn’t answer either.' });
  p = pasted({ OpenRouter: 'blocked' }, 'OpenRouter');
  await assert.rejects(p.ask(), { message: OFFLINE });

  // ---- "Test keys" asks exactly the key it names ----
  p = pasted({ OpenRouter: 401, Gemini: 'never' }, 'Gemini', 'OpenRouter');
  await assert.rejects(p.ask({ only: true }), /OpenRouter key isn't working/);
  assert.deepEqual(p.take(), ['OpenRouter']);

  // ---- A file only one of them can read goes to that one; the other key stays first for the next message ----
  const heic = [{ role: 'user', parts: [{ text: 'look' }, { inlineData: { mimeType: 'image/heic', data: 'AAAA' } }] }];
  p = pasted({ OpenRouter: 'OpenRouter here.', Gemini: 'A photo.' }, 'Gemini', 'OpenRouter');
  assert.equal(await p.ask({ contents: heic }), 'A photo.');
  assert.deepEqual(p.take(), ['Gemini']);
  assert.equal(await p.ask(), 'OpenRouter here.');
  p = pasted({}, 'Claude', 'OpenRouter');
  await assert.rejects(p.ask({ contents: heic }), /^Error: OpenRouter can't read image\/heic\..* Nothing was sent\.$/);
  assert.deepEqual(p.take(), []);

  // ---- Silence is given up sooner when another key is ready (streamed answers only) ----
  const firstWait = async (more, ...ais) => { const q = pasted({ OpenRouter: 401, Gemini: 401 }, ...ais); await q.ask({ onPartial: () => {}, ...more }).catch(() => {}); return q.waits[0]; };
  assert.equal(await firstWait({ stream: true }, 'Gemini', 'OpenRouter'), 10000);
  assert.equal(await firstWait({ stream: true }, 'OpenRouter'), 20000);
  assert.equal(await firstWait({ stream: false }, 'Gemini', 'OpenRouter'), 20000);

  console.log('several keys tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
