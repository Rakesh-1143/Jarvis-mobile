'use strict';
// Streaming Gemini chat (frontend/gemini-chat.js) with a fake fetch: no network, no real key.
const assert = require('node:assert/strict');
const { ask, sseParser, textOf } = require('../frontend/gemini-chat.js');

const KEY = 'test-key-not-real';
const event = (text, extra = {}) => `data: ${JSON.stringify({ candidates: [{ content: { parts: [{ text, ...extra }] } }] })}\n\n`;

function streamResponse(chunks, status = 200) {
  const enc = new TextEncoder();
  return {
    ok: status >= 200 && status < 300,
    status,
    body: new ReadableStream({ start(c) { for (const ch of chunks) c.enqueue(enc.encode(ch)); c.close(); } }),
    json: async () => { throw new Error('a stream has no JSON body'); }
  };
}
const jsonResponse = (data, status = 200) => ({ ok: status >= 200 && status < 300, status, json: async () => data });

(async () => {
  // The parser handles events split anywhere, CRLF line ends, and skips thought parts.
  const feed = sseParser();
  const whole = event('Hello ') + event('thinking...', { thought: true }) + event('Boss').replace(/\n/g, '\r\n');
  const got = [];
  for (let i = 0; i < whole.length; i += 7) got.push(...feed(whole.slice(i, i + 7)));
  got.push(...feed('', true));
  assert.equal(got.map(textOf).join(''), 'Hello Boss');
  assert.throws(() => sseParser()('data: {"error":{"message":"quota exceeded"}}\n\n'), /quota exceeded/);

  // Streaming: onPartial sees the text grow, the stream URL is used, and the key goes in a header (not the URL).
  const partials = [];
  let seen;
  const reply = await ask({
    apiKey: KEY, contents: [], system: 's', stream: true, onPartial: (t) => partials.push(t),
    fetchImpl: async (url, init) => { seen = { url, init }; return streamResponse([event('Hi'), event(' there'), event(' Boss')]); }
  });
  assert.equal(reply, 'Hi there Boss');
  assert.deepEqual(partials, ['Hi', 'Hi there', 'Hi there Boss']);
  assert.match(seen.url, /:streamGenerateContent\?alt=sse$/);
  assert.ok(!seen.url.includes(KEY));
  assert.equal(seen.init.headers['x-goog-api-key'], KEY);

  // Without onPartial it uses the one-shot endpoint.
  const plain = await ask({ apiKey: KEY, contents: [], system: 's', fetchImpl: async (url) => {
    assert.match(url, /:generateContent$/);
    return jsonResponse({ candidates: [{ content: { parts: [{ text: 'x', thought: true }, { text: 'Done' }] } }] });
  } });
  assert.equal(plain, 'Done');

  // A busy model falls through to the next one; a bad key stops at once.
  const urls = [];
  const next = await ask({ apiKey: KEY, contents: [], system: 's', models: ['m1', 'm2'], fetchImpl: async (url) => {
    urls.push(url);
    return url.includes('m1') ? jsonResponse({ error: { message: 'The model is overloaded' } }, 503) : jsonResponse({ candidates: [{ content: { parts: [{ text: 'ok' }] } }] });
  } });
  assert.equal(next, 'ok');
  assert.equal(urls.length, 2);
  let calls = 0;
  await assert.rejects(ask({ apiKey: KEY, contents: [], system: 's', models: ['m1', 'm2'], fetchImpl: async () => { calls++; return jsonResponse({ error: { message: 'API key not valid' } }, 400); } }), /API key not valid/);
  assert.equal(calls, 1);

  // A model that refuses the thinking setting is asked again without it.
  const bodies = [];
  const retried = await ask({ apiKey: KEY, contents: [], system: 's', models: ['gemini-3-test'], fetchImpl: async (url, init) => {
    bodies.push(JSON.parse(init.body));
    return bodies.length === 1 ? jsonResponse({ error: { message: 'thinking_level is not supported' } }, 400) : jsonResponse({ candidates: [{ content: { parts: [{ text: 'plain' }] } }] });
  } });
  assert.equal(retried, 'plain');
  assert.ok(bodies[0].generationConfig && !bodies[1].generationConfig);

  await assert.rejects(ask({ apiKey: '', contents: [], system: 's' }), /API key/);
  console.log('gemini-chat streaming tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
