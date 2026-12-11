'use strict';
// Round 7 (server): Wikipedia finds the subject before the word ("taj mahal wikipedia") and in "tell me about X from
// wikipedia", and a missing exact title falls back to Wikipedia's own search. Skill routes refuse text over 1000 characters.
const assert = require('node:assert/strict');
const { wikipediaAnswer, wikipediaSubject } = require('../backend/wikipedia-tool');
const { startServer } = require('./helpers/start-server.cjs');

const ok = (body) => ({ ok: true, status: 200, json: async () => body });
const missing = () => ({ ok: false, status: 404, json: async () => ({}) });

(async () => {
  const subjects = {
    'taj mahal wikipedia': 'taj mahal', 'tell me about Taj Mahal from wikipedia': 'Taj Mahal', 'about black holes on wikipedia': 'black holes',
    'wikipedia charminar': 'charminar', 'search wikipedia for alan turing': 'alan turing', 'wiki search for python': 'python',
    'search charminar on wikipedia': 'charminar', 'what does wikipedia say about black holes': 'black holes',
    'show me the wikipedia page for Hyderabad': 'Hyderabad', 'taj mahal wikipedia page': 'taj mahal', 'Wikipedia: Ada Lovelace?': 'Ada Lovelace',
    'wikipedia A Tale of Two Cities': 'A Tale of Two Cities', wikipedia: '', 'open wikipedia': '', 'wikipedia page': ''
  };
  for (const [said, want] of Object.entries(subjects)) assert.equal(wikipediaSubject(said), want, said);

  // Found at once: one call, to the summary endpoint on en.wikipedia.org with a user agent.
  let calls = [];
  const direct = async (url, init) => { calls.push({ url, init }); return ok({ title: 'Taj Mahal', extract: 'A mausoleum in Agra.', content_urls: { desktop: { page: 'https://en.wikipedia.org/wiki/Taj_Mahal' } } }); };
  const found = await wikipediaAnswer('taj mahal wikipedia', direct);
  assert.deepEqual([found.executed, found.message, found.url, found.source], [true, 'Taj Mahal: A mausoleum in Agra.', 'https://en.wikipedia.org/wiki/Taj_Mahal', 'Wikipedia']);
  assert.equal(calls.length, 1);
  assert.equal(calls[0].url, 'https://en.wikipedia.org/api/rest_v1/page/summary/taj_mahal');
  assert.match(calls[0].init.headers['user-agent'], /^KALKI-/);

  // 404: Wikipedia's search finds the title, and that page's summary is used.
  calls = [];
  const fallback = async (url) => {
    calls.push(url);
    if (url.includes('/page/summary/Sachin_Tendulkar')) return ok({ title: 'Sachin Tendulkar', extract: 'An Indian former cricketer.' });
    if (url.includes('/page/summary/')) return missing();
    if (url.includes('action=opensearch')) return ok(['sachin tendulkr', ['Sachin Tendulkar'], [''], ['https://en.wikipedia.org/wiki/Sachin_Tendulkar']]);
    throw new Error(`unexpected ${url}`);
  };
  const searched = await wikipediaAnswer('tell me about sachin tendulkr from wikipedia', fallback);
  assert.equal(searched.executed, true);
  assert.equal(searched.message, 'Sachin Tendulkar: An Indian former cricketer.');
  assert.equal(searched.url, 'https://en.wikipedia.org/wiki/Sachin_Tendulkar', 'a page link even when the summary has none');
  assert.equal(calls.length, 3);
  assert.match(calls[1], /^https:\/\/en\.wikipedia\.org\/w\/api\.php\?action=opensearch&search=sachin%20tendulkr&limit=1&namespace=0&format=json$/);

  // Review fix: a title that differs only in case ("taj mahal" → "Taj Mahal") is still looked up; titles are case-sensitive.
  calls = [];
  const cased = await wikipediaAnswer('wikipedia taj mahal', async (url) => {
    calls.push(url);
    if (url.includes('/page/summary/Taj_Mahal')) return ok({ title: 'Taj Mahal', extract: 'A mausoleum in Agra.' });
    if (url.includes('/page/summary/')) return missing();
    return ok(['taj mahal', ['Taj Mahal'], [''], ['']]);
  });
  assert.deepEqual([cased.executed, cased.message, calls.length], [true, 'Taj Mahal: A mausoleum in Agra.', 3]);
  // The same exact title is not fetched twice.
  calls = [];
  await wikipediaAnswer('wikipedia Qwxzzy', async (url) => { calls.push(url); return url.includes('opensearch') ? ok(['Qwxzzy', ['Qwxzzy'], [], []]) : missing(); });
  assert.equal(calls.length, 2);

  // Nothing found by either: the same "couldn't find" reply as before.
  const none = await wikipediaAnswer('wikipedia qwxzzy', async (url) => (url.includes('opensearch') ? ok(['qwxzzy', [], [], []]) : missing()));
  assert.deepEqual([none.executed, none.notFound], [false, true]);
  assert.match(none.message, /couldn’t find a Wikipedia page called “qwxzzy”/);
  // No subject: no call at all.
  let anyCall = false;
  const empty = await wikipediaAnswer('open wikipedia', async () => { anyCall = true; return ok({}); });
  assert.deepEqual([empty.executed, empty.message, anyCall], [false, 'Please tell me what to search on Wikipedia.', false]);
  // A provider error is thrown, so the server says Wikipedia is unavailable instead of inventing an answer.
  await assert.rejects(wikipediaAnswer('wikipedia india', async () => ({ ok: false, status: 503, json: async () => ({}) })), /unavailable/);
  await assert.rejects(wikipediaAnswer('wikipedia qwxzzy', async (url) => (url.includes('opensearch') ? { ok: false, status: 500 } : missing())), /unavailable/);

  // On the real server (outside providers time out at once): the route still answers, and skill routes refuse long text.
  const srv = await startServer();
  const post = (path, body) => fetch(`${srv.base}${path}`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
  try {
    const wiki = (await (await post('/api/command', { text: 'taj mahal wikipedia' })).json()).result;
    assert.equal(wiki.tool, 'wikipedia');
    assert.equal(wiki.executed, false);
    assert.match(wiki.message, /Wikipedia search is temporarily unavailable/, 'no network in tests: unavailable, not "say what to search"');
    for (const route of ['/api/skills/stay-in-touch', '/api/skills/day-organizer', '/api/skills/whatsapp-audio', '/api/skills/unavailable-time-reply-drafts']) {
      for (const body of [{ text: `show ${'x'.repeat(1001)}` }, { command: `show ${'x'.repeat(1001)}` }]) {
        const r = await post(route, body);
        assert.equal(r.status, 400, route);
        assert.match((await r.json()).message, /Message too long/, route);
      }
    }
    const fine = await post('/api/skills/stay-in-touch', { text: `show ${'x'.repeat(990)}` });
    assert.equal(fine.status, 200, 'up to 1000 characters is fine');
  } finally {
    await srv.stop();
  }
  console.log('round 7 server wikipedia tests passed');
})().catch((error) => { console.error(error); process.exit(1); });
