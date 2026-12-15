'use strict';
// Round 7: Gemini errors get plain messages (frontend/gemini-chat.js), never Google's own text or links. Mock fetch, no network.
const assert = require('node:assert/strict');
const { ask, geminiErrorText } = require('../frontend/gemini-chat.js');

const KEY = 'AIza-test-not-a-real-key';
const json = (data, status) => ({ ok: status < 300, status, json: async () => data });
const LINK = 'https://ai.google.dev/gemini-api/docs/rate-limits';

async function failWith(status, error, models = ['m1', 'm2']) {
  const urls = [];
  const fetchImpl = async (url) => { urls.push(url); return json({ error }, status); };
  let message = '';
  await ask({ apiKey: KEY, contents: [], system: 's', models, fetchImpl }).catch((e) => { message = e.message; });
  assert.ok(message, 'ask must reject');
  assert.doesNotMatch(message, /https?:|googleapis|ai\.google|RESOURCE_EXHAUSTED|INVALID_ARGUMENT/, message);
  return { message, calls: urls.length };
}

(async () => {
  // Key problems (400 with key words, 401, 403): ask for a new key, and don't try other models.
  let r = await failWith(400, { code: 400, message: 'API key not valid. Please pass a valid API key.', status: 'INVALID_ARGUMENT', details: [{ reason: 'API_KEY_INVALID' }] });
  assert.equal(r.message, "Your Gemini key isn't working. Paste a new key in Settings."); assert.equal(r.calls, 1);
  r = await failWith(403, { code: 403, message: `Method doesn't allow unregistered callers. See ${LINK}`, status: 'PERMISSION_DENIED' });
  assert.equal(r.message, "Your Gemini key isn't working. Paste a new key in Settings."); assert.equal(r.calls, 1);
  r = await failWith(403, { code: 403, message: 'Generative Language API has not been used in project 123 before or it is disabled.' });
  assert.match(r.message, /Gemini key isn't working/);

  // 429: per-day vs per-minute quota, told apart from Google's message and details.
  r = await failWith(429, { code: 429, message: `You exceeded your current quota, please check your plan and billing details. For more information on this error, head to: ${LINK}`, status: 'RESOURCE_EXHAUSTED',
    details: [{ '@type': 'type.googleapis.com/google.rpc.QuotaFailure', violations: [{ quotaId: 'GenerateRequestsPerDayPerProjectPerModel-FreeTier' }] }] });
  assert.match(r.message, /used up today's free requests/); assert.equal(r.calls, 2, 'quota is per model: the next model is tried');
  r = await failWith(429, { code: 429, message: 'Quota exceeded for metric: generate_content_free_tier_requests. Please retry in 41.2s.', status: 'RESOURCE_EXHAUSTED',
    details: [{ violations: [{ quotaId: 'GenerateRequestsPerMinutePerProjectPerModel-FreeTier' }] }] });
  assert.equal(r.message, 'Gemini is getting too many requests from your key. Wait a minute and try again.');
  r = await failWith(429, { code: 429, message: 'Resource has been exhausted (e.g. check quota).' });
  assert.match(r.message, /usage limit\. Wait a minute/);

  // 5xx: try again shortly, after trying the other models.
  r = await failWith(503, { code: 503, message: 'The model is overloaded. Please try again later.', status: 'UNAVAILABLE' });
  assert.equal(r.message, 'Gemini is busy right now. Please try again shortly.'); assert.equal(r.calls, 2);
  r = await failWith(500, { code: 500, message: 'An internal error has occurred.', status: 'INTERNAL' });
  assert.equal(r.message, 'Gemini is busy right now. Please try again shortly.'); assert.equal(r.calls, 2);
  r = await failWith(500, {});
  assert.equal(r.message, 'Gemini is busy right now. Please try again shortly.');

  // Other 400s, region blocks and an error inside a stream are plain too.
  r = await failWith(400, { code: 400, message: 'Request contains an invalid argument.', status: 'INVALID_ARGUMENT' });
  assert.match(r.message, /^Gemini could not answer that message/); assert.equal(r.calls, 1);
  r = await failWith(400, { code: 400, message: 'User location is not supported for the API use.', status: 'FAILED_PRECONDITION' });
  assert.match(r.message, /region/);
  assert.equal(geminiErrorText(0, { message: 'quota exceeded for requests per day' }), geminiErrorText(429, { message: 'per day' }));
  assert.match(geminiErrorText(0, { message: `something odd ${LINK}` }), /^Gemini's reply failed/);

  // A good reply still comes back as before.
  const ok = await ask({ apiKey: KEY, contents: [], system: 's', models: ['m1'], fetchImpl: async () => json({ candidates: [{ content: { parts: [{ text: 'fine' }] } }] }, 200) });
  assert.equal(ok, 'fine');
  console.log('round7 web gemini tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
