'use strict';
// Streaming Gemini chat (frontend/gemini-chat.js) with a fake fetch: no network, no real key.
const assert = require('node:assert/strict');
const { ask, sseParser, textOf, claudeMessages, isClaudeKey, CLAUDE_MODEL } = require('../frontend/gemini-chat.js');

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
  await assert.rejects(ask({ apiKey: KEY, contents: [], system: 's', models: ['m1', 'm2'], fetchImpl: async () => { calls++; return jsonResponse({ error: { message: 'API key not valid' } }, 400); } }), /Your Gemini key isn't working\. Paste a new key in Settings\./);
  assert.equal(calls, 1);

  // A model that refuses the thinking setting is asked again without it.
  const bodies = [];
  const retried = await ask({ apiKey: KEY, contents: [], system: 's', models: ['gemini-3-test'], fetchImpl: async (url, init) => {
    bodies.push(JSON.parse(init.body));
    return bodies.length === 1 ? jsonResponse({ error: { message: 'thinking_level is not supported' } }, 400) : jsonResponse({ candidates: [{ content: { parts: [{ text: 'plain' }] } }] });
  } });
  assert.equal(retried, 'plain');
  assert.ok(bodies[0].generationConfig && !bodies[1].generationConfig);

  // A request that never answers times out and the next model is tried.
  const hung = [];
  const afterStall = await ask({ apiKey: KEY, contents: [], system: 's', models: ['slow', 'fast'], stallMs: 50, fetchImpl: (url, init) => {
    hung.push(url);
    if (url.includes('fast')) return Promise.resolve(jsonResponse({ candidates: [{ content: { parts: [{ text: 'quick' }] } }] }));
    return new Promise((_, reject) => init.signal.addEventListener('abort', () => reject(new Error('aborted'))));
  } });
  assert.equal(afterStall, 'quick');
  assert.equal(hung.length, 2);
  await assert.rejects(ask({ apiKey: KEY, contents: [], system: 's', models: ['slow'], stallMs: 30,
    fetchImpl: (url, init) => new Promise((_, reject) => init.signal.addEventListener('abort', () => reject(new Error('aborted')))) }), /timed out/);

  // A stream that breaks after some words keeps them instead of starting over on another model.
  let streamCalls = 0;
  const enc = new TextEncoder();
  const cut = await ask({ apiKey: KEY, contents: [], system: 's', stream: true, models: ['m1', 'm2'], onPartial: () => {}, fetchImpl: async () => {
    streamCalls++;
    return { ok: true, status: 200, body: (() => { let n = 0; return new ReadableStream({ pull(c) { if (n++ === 0) c.enqueue(enc.encode(event('Once upon'))); else c.error(new Error('connection reset')); } }); })() };
  } });
  assert.equal(streamCalls, 1);
  assert.match(cut, /^Once upon … \(the reply was cut off\)$/);

  await assert.rejects(ask({ apiKey: '', contents: [], system: 's' }), /^Error: No AI key is set\. Add your Gemini, Claude or OpenRouter key in Settings\.$/);

  // No connection: fetch rejects with a TypeError. The reply says so in plain English, and the next model isn't tried.
  let offlineCalls = 0;
  const noNet = async () => { offlineCalls++; throw new TypeError('Failed to fetch'); };
  await assert.rejects(ask({ apiKey: KEY, contents: [], system: 's', models: ['m1', 'm2'], fetchImpl: noNet }), /^Error: You’re offline\. Check your connection and try again\.$/);
  assert.equal(offlineCalls, 1);
  await assert.rejects(ask({ apiKey: 'sk-ant-test-not-real', contents: [], system: 's', fetchImpl: noNet }), /You’re offline/);
  // No Telugu-English left in the error texts.
  const chatSource = require('node:fs').readFileSync(require('node:path').join(__dirname, '..', 'frontend', 'gemini-chat.js'), 'utf8');
  assert.doesNotMatch(chatSource, /nundi|raledu|cheyyaledu/);

  // Bring your own Claude key: an "sk-ant-" key goes to Anthropic with Claude-shaped turns.
  const CLAUDE_KEY = 'sk-ant-test-not-real';
  assert.equal(isClaudeKey(CLAUDE_KEY), true);
  assert.equal(isClaudeKey(KEY), false);
  const turns = [
    { role: 'model', parts: [{ text: 'stray greeting' }] },
    { role: 'user', parts: [{ text: 'what is this' }, { inlineData: { mimeType: 'image/png', data: 'AAAA' } }] },
    { role: 'model', parts: [{ text: 'A cat.' }] },
    { role: 'user', parts: [{ text: 'thanks' }] }
  ];
  const msgs = claudeMessages(turns);
  assert.deepEqual(msgs.map((m) => m.role), ['user', 'assistant', 'user']);
  assert.equal(msgs[0].content[1].type, 'image');
  assert.equal(msgs[0].content[1].source.media_type, 'image/png');

  let claudeReq = null;
  const once = await ask({ apiKey: CLAUDE_KEY, contents: turns, system: 'be brief', fetchImpl: async (url, init) => {
    claudeReq = { url, init, body: JSON.parse(init.body) };
    return jsonResponse({ content: [{ type: 'thinking', thinking: '' }, { type: 'text', text: 'You are welcome, Boss.' }], stop_reason: 'end_turn' });
  } });
  assert.equal(once, 'You are welcome, Boss.');
  assert.equal(claudeReq.url, 'https://api.anthropic.com/v1/messages');
  assert.equal(claudeReq.init.headers['x-api-key'], CLAUDE_KEY);
  assert.equal(claudeReq.init.headers['anthropic-dangerous-direct-browser-access'], 'true');
  assert.equal(claudeReq.body.model, CLAUDE_MODEL);
  assert.equal(claudeReq.body.system, 'be brief');
  assert.equal('temperature' in claudeReq.body, false);
  assert.ok(!claudeReq.url.includes(CLAUDE_KEY), 'key never in the URL');

  const claudeEvent = (text) => `event: content_block_delta\ndata: ${JSON.stringify({ type: 'content_block_delta', index: 0, delta: { type: 'text_delta', text } })}\n\n`;
  const claudeSeen = [];
  const streamed = await ask({ apiKey: CLAUDE_KEY, contents: turns, system: 's', stream: true, onPartial: (t) => claudeSeen.push(t), fetchImpl: async (url, init) => {
    assert.equal(JSON.parse(init.body).stream, true);
    return streamResponse(['event: message_start\ndata: {"type":"message_start","message":{}}\n\n', claudeEvent('Hi '), claudeEvent('Boss'), 'event: message_stop\ndata: {"type":"message_stop"}\n\n']);
  } });
  assert.equal(streamed, 'Hi Boss');
  assert.deepEqual(claudeSeen, ['Hi ', 'Hi Boss']);

  await assert.rejects(ask({ apiKey: CLAUDE_KEY, contents: turns, system: 's', fetchImpl: async () => jsonResponse({ error: { type: 'authentication_error', message: 'invalid x-api-key' } }, 401) }), /Claude key was refused/);
  await assert.rejects(ask({ apiKey: CLAUDE_KEY, contents: turns, system: 's', fetchImpl: async () => jsonResponse({ error: { message: 'Your credit balance is too low' } }, 400) }), /out of credit/);
  console.log('gemini-chat streaming tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
