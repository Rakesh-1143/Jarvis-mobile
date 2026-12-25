'use strict';
// Bring your own OpenRouter key ("sk-or-"): the page asks free models only, moves to another one when the first is
// busy, and gives plain reasons for OpenRouter's limits (frontend/gemini-chat.js). Fake fetch: no network, no real key.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { ask, aiName, attachmentProblem, openRouterMessages, openRouterErrorText, OPENROUTER_MODELS } = require('../frontend/gemini-chat.js');

const KEY = 'sk-or-v1-not-a-real-key';
const [USUAL, ANY] = OPENROUTER_MODELS;
const hello = [{ role: 'user', parts: [{ text: 'hello' }] }];
const json = (data, status = 200) => ({ ok: status < 300, status, json: async () => data });
const refusal = (status, message) => json({ error: { code: status, message } }, status);
const words = (text) => json({ choices: [{ message: { role: 'assistant', content: text } }] });
const event = (text) => `data: ${JSON.stringify({ choices: [{ delta: { content: text } }] })}\n\n`;
const WAITING = ': OPENROUTER PROCESSING\n\n';
const stream = (...chunks) => ({ ok: true, status: 200, body: new ReadableStream({ start(c) { for (const ch of chunks) c.enqueue(new TextEncoder().encode(ch)); c.close(); } }) });

/** Asks with a fake OpenRouter: answers has each model's reply, or a function of the request. */
async function talk(answers, options = {}) {
  const asked = [];
  const run = ask({ apiKey: KEY, contents: hello, system: 'be brief', ...options, fetchImpl: async (url, init) => {
    const body = JSON.parse(init.body);
    asked.push({ url, init, body });
    const a = answers[body.model];
    return typeof a === 'function' ? a(body, init) : a;
  } });
  const [result] = await Promise.allSettled([run]);
  return { asked, models: asked.map((a) => a.body.model), reply: result.value, error: result.reason?.message };
}

(async () => {
  assert.deepEqual([KEY, 'sk-ant-api03-x', 'AIzaX', 'AQ.x'].map(aiName), ['OpenRouter', 'Claude', 'Gemini', 'Gemini']);
  for (const model of OPENROUTER_MODELS) assert.match(model, /:free$|^openrouter\/free$/, 'a key without credit can use it');
  // The phone app starts with the same free models.
  const app = fs.readFileSync(path.join(__dirname, '../android/app/src/main/java/com/growthos/jarvis/AiProvider.java'), 'utf8');
  assert.ok(app.includes(`"openrouter.ai/keys",\n            "${USUAL}"`) && app.includes(`ANY_FREE = "${ANY}"`), 'page and app use the same free models');

  // The request: OpenRouter only, the key in a header, the free model, and no thinking first.
  const plain = await talk({ [USUAL]: words('Hi Boss.') });
  assert.equal(plain.reply, 'Hi Boss.');
  assert.equal(plain.asked.length, 1);
  assert.equal(plain.asked[0].url, 'https://openrouter.ai/api/v1/chat/completions');
  assert.equal(plain.asked[0].init.headers.Authorization, `Bearer ${KEY}`);
  assert.deepEqual(plain.asked[0].body, { model: USUAL, messages: [{ role: 'system', content: 'be brief' }, { role: 'user', content: 'hello' }], max_tokens: 4096, reasoning: { effort: 'none' } });

  // Streaming: the comments OpenRouter sends while a model starts are skipped.
  const seen = [];
  const streamed = await talk({ [USUAL]: stream(WAITING, event('Hi '), WAITING + event('Boss'), 'data: {"choices":[],"usage":{}}\n\n', 'data: [DONE]\n\n') }, { stream: true, onPartial: (t) => seen.push(t) });
  assert.equal(streamed.reply, 'Hi Boss');
  assert.deepEqual(seen, ['Hi ', 'Hi Boss']);
  assert.equal(streamed.asked[0].body.stream, true);

  // Busy, withdrawn, or failed after it started (an error inside a 200 reply): the other free model answers.
  const inside = { error: { code: 502, message: 'Provider disconnected' } };
  for (const bad of [refusal(429, 'Provider returned error'), refusal(503, 'No instances available'), refusal(404, `No endpoints found for ${USUAL}.`), json(inside), json({ choices: [] })]) {
    const next = await talk({ [USUAL]: bad, [ANY]: words('From another one.') });
    assert.equal(next.reply, 'From another one.');
    assert.deepEqual(next.models, [USUAL, ANY]);
  }
  const cut = await talk({ [USUAL]: stream(WAITING, `data: ${JSON.stringify(inside)}\n\n`), [ANY]: stream(event('Here.')) }, { stream: true, onPartial: () => {} });
  assert.equal(cut.reply, 'Here.');

  // A model stuck behind keep-alive comments counts as too slow, although its line is never silent.
  const stuck = (body, init) => {
    let timer;
    return { ok: true, status: 200, body: new ReadableStream({
      start(c) { timer = setInterval(() => c.enqueue(new TextEncoder().encode(WAITING)), 10); init.signal.addEventListener('abort', () => { clearInterval(timer); c.error(new Error('aborted')); }); }
    }) };
  };
  const slow = await talk({ [USUAL]: stuck, [ANY]: stream(event('Quick.')) }, { stream: true, onPartial: () => {}, stallMs: 60 });
  assert.equal(slow.reply, 'Quick.');
  assert.match((await talk({ [USUAL]: stuck, [ANY]: stuck }, { stream: true, onPartial: () => {}, stallMs: 40 })).error, /timed out/);

  // A model that must think is asked again without the setting.
  const thinker = await talk({ [USUAL]: (body) => (body.reasoning ? refusal(400, 'Reasoning is mandatory for this endpoint and cannot be disabled.') : words('Thought first.')) });
  assert.equal(thinker.reply, 'Thought first.');
  assert.equal(thinker.asked.length, 2);

  // The key, its credit and its own limits are the same for every free model: said at once, in plain words.
  for (const [status, message, expected] of [
    [401, 'User not found.', /key isn't working\. Paste a new key in Settings/],
    [402, 'Insufficient credits', /out of credit/],
    [403, 'Your input was flagged', /refused that message/],
    [429, 'Rate limit exceeded: free-models-per-day. Add 10 credits to unlock 1000 free model requests per day', /used up today's free requests.*5:30 AM in India/],
    [429, 'Rate limit exceeded: free-models-per-min. ', /Wait a minute/]
  ]) {
    const stop = await talk({ [USUAL]: refusal(status, message), [ANY]: words('never') });
    assert.match(stop.error, expected);
    assert.equal(stop.asked.length, 1, `${status} is not asked again`);
  }
  const blocked = refusal(404, 'No endpoints found matching your data policy (Free model training). Configure: https://openrouter.ai/settings/privacy');
  assert.match((await talk({ [USUAL]: blocked, [ANY]: blocked })).error, /privacy settings block free models/);
  assert.match((await talk({ [USUAL]: refusal(429, 'Provider returned error'), [ANY]: refusal(502, 'Bad gateway') })).error, /busy right now/);
  assert.doesNotMatch(openRouterErrorText(500, { message: 'internal detail xyz' }), /xyz/);
  const offline = await talk({ [USUAL]: () => { throw new TypeError('Failed to fetch'); } });
  assert.match(offline.error, /You’re offline/);
  assert.equal(offline.asked.length, 1);

  // Files: pictures and PDFs as data links (PDFs with OpenRouter's free reader), text files as text.
  const file = (mimeType, data) => [{ role: 'user', parts: [{ text: 'what is this' }, { inlineData: { mimeType, data } }] }];
  assert.deepEqual(openRouterMessages('s', [...file('image/png', 'AAAA'), { role: 'model', parts: [{ text: 'A cat.' }] }, ...hello]), [
    { role: 'system', content: 's' },
    { role: 'user', content: [{ type: 'text', text: 'what is this' }, { type: 'image_url', image_url: { url: 'data:image/png;base64,AAAA' } }] },
    { role: 'assistant', content: 'A cat.' }, { role: 'user', content: 'hello' }]);
  assert.equal(openRouterMessages('s', file('text/plain', Buffer.from('notes').toString('base64')))[1].content, 'what is this\n\nnotes');
  const pdf = await talk({ [USUAL]: words('A bill.') }, { contents: file('application/pdf', 'JVBE') });
  assert.equal(pdf.asked[0].body.messages[1].content[1].file.file_data, 'data:application/pdf;base64,JVBE');
  assert.deepEqual(pdf.asked[0].body.plugins, [{ id: 'file-parser', pdf: { engine: 'cloudflare-ai' } }]);
  assert.match(attachmentProblem('image/heic', KEY, 'pic.heic'), /^OpenRouter can't read pic\.heic/);
  assert.equal(attachmentProblem('application/pdf', KEY), '');

  // Settings: the shape is accepted, and a Claude or cut-off key isn't taken for one.
  const script = fs.readFileSync(path.join(__dirname, '../frontend/script.js'), 'utf8');
  const shape = new Function(`return ${script.match(/const plausibleOpenRouterKey = (\/.*\/)\.test\(value\);/)[1]}`)();
  assert.equal(shape.test(`sk-or-v1-${'0a'.repeat(32)}`), true);
  for (const bad of ['sk-or-v1-short', `sk-ant-api03-${'a'.repeat(40)}`, `sk-or-v1-${'a'.repeat(30)} x`]) assert.equal(shape.test(bad), false);
  console.log('OpenRouter chat tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
