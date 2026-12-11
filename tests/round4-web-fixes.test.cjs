'use strict';
// Round 4 (web and server): time and timer replies follow the person's time zone and language, weather understands
// "tomorrow" and the page's city, and the beta page can redeem an activation key. No real network is used.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const T = require('../backend/everyday-tools.js');
const W = require('../backend/weather-tool.js');
const R = require('../frontend/command-router.js');
const { startServer } = require('./helpers/start-server.cjs');

(async () => {
  // 1. Time: the page's zone, in English unless the language starts with "te"; a bad zone falls back to IST.
  const at = new Date('2026-06-01T12:00:00Z');
  assert.equal(T.validTimeZone('America/New_York'), 'America/New_York');
  for (const bad of ['Mars/Base', '', 42, null, 'x'.repeat(80)]) assert.equal(T.validTimeZone(bad), null, String(bad));
  const ny = T.timeAnswer('what time is it', at, { timeZone: 'America/New_York', language: 'en-US' });
  assert.match(ny.message, /^It’s 8:00 am \(America\/New_York\)\.$/i);
  assert.equal(ny.timeZone, 'America/New_York');
  assert.match(T.timeAnswer('what time is it', at, { timeZone: 'Asia/Kolkata', language: 'en-IN' }).message, /^It’s 5:30 pm \(IST\)\.$/i);
  assert.match(T.timeAnswer('what time is it', at, { timeZone: 'Asia/Kolkata', language: 'te-IN' }).message, /^ఇప్పుడు సమయం 5:30 pm \(IST\)\.$/i);
  assert.match(T.timeAnswer('what time is it', at, { timeZone: 'Mars/Base' }).message, /^It’s 5:30 pm \(IST\)\.$/i, 'unknown zone: IST');
  assert.match(T.timeAnswer('what time is it in Tokyo', at, { timeZone: 'America/New_York' }).message, /9:00 pm.*Asia\/Tokyo/i, 'a city still wins');
  assert.match(T.timeAnswer('time in india', at, { timeZone: 'Europe/London' }).message, /5:30 pm \(IST\)/i);
  // Timer reply: English by default, Telugu when asked for.
  assert.match(T.runLocalTool('timer', 'set a timer for 5 minutes').message, /^Timer started for 5 minute\(s\)\./);
  assert.match(T.runLocalTool('timer', 'set a timer for 5 minutes', { language: 'te' }).message, /start చేశాను/);
  assert.match(T.runLocalTool('timer', 'set a timer for 30 seconds', { language: 'en-GB' }).message, /30 seconds/);

  // The page sends its zone and its language (Settings first, then the browser's).
  const env = (zone, lang) => ({ Intl: { DateTimeFormat: () => ({ resolvedOptions: () => ({ timeZone: zone }) }) }, navigator: { language: lang } });
  assert.deepEqual(R.requestContext({}, env('Europe/Paris', 'fr-FR')), { timeZone: 'Europe/Paris', language: 'fr-FR' });
  assert.deepEqual(R.requestContext({ language: 'telugu' }, env('Asia/Kolkata', 'en-IN')), { timeZone: 'Asia/Kolkata', language: 'te' });
  assert.equal(R.requestContext({ language: 'teluglish' }, env('Asia/Kolkata', 'te-IN')).language, 'en-IN', 'Teluglish is Latin letters');
  assert.equal(R.requestContext({ language: 'auto' }, env('Asia/Kolkata', 'te-IN')).language, 'te-IN');
  assert.deepEqual(R.requestContext(null, { Intl: { DateTimeFormat: () => { throw new Error('no Intl'); } } }), { timeZone: '', language: 'en' });
  const script = fs.readFileSync(path.join(__dirname, '..', 'frontend', 'script.js'), 'utf8');
  assert.match(script, /JSON\.stringify\(\{ text, \.\.\.\(window\.KalkiRouter\.requestContext/, 'commands carry the context');
  assert.ok(script.split('\n').length <= 923, 'script.js did not grow');

  // 2. Weather: "tomorrow" uses a 2-day forecast; the place comes from the words, the page, the zone, then Hyderabad.
  assert.equal(W.weatherPlace('weather in Delhi tomorrow'), 'Delhi');
  assert.equal(W.weatherPlace('weather for tomorrow in new york?'), 'new york');
  assert.equal(W.weatherPlace('what is the weather tomorrow'), '');
  assert.equal(W.weatherPlace('weather at the moment'), '');
  assert.equal(W.wantsTomorrow('will it rain tomorrow, weather'), true);
  assert.equal(W.wantsTomorrow('weather in Delhi'), false);
  assert.equal(W.zoneCity('America/New_York'), 'New York');
  assert.equal(W.zoneCity('Asia/Kolkata'), '');
  assert.equal(W.zoneCity('Not/AZone'), '');
  assert.deepEqual(W.sentCoordinates({ latitude: 17.4, longitude: 78.5 }), { latitude: 17.4, longitude: 78.5 });
  assert.equal(W.sentCoordinates({ latitude: 200, longitude: 0 }), null);
  assert.equal(W.sentCoordinates({}), null);
  const calls = [];
  const fake = (routes) => async (url) => { calls.push(url); const hit = Object.keys(routes).find((k) => url.includes(k)); return { ok: Boolean(hit), json: async () => routes[hit] }; };
  const routes = {
    'geocoding-api': { results: [{ name: 'Delhi', country: 'India', latitude: 28.6, longitude: 77.2 }] },
    'forecast_days=2': { daily: { temperature_2m_max: [30, 33.4], temperature_2m_min: [20, 22.6], precipitation_probability_max: [10, 70], weather_code: [0, 61] } },
    'current=': { current: { temperature_2m: 25.2, relative_humidity_2m: 40, weather_code: 0, wind_speed_10m: 9.6 } }
  };
  const tomorrow = await W.weatherAnswer('weather in Delhi tomorrow', {}, fake(routes));
  assert.equal(tomorrow.message, 'Tomorrow in Delhi, India: high 33°C, low 23°C, rain, 70% chance of rain.');
  assert.match(calls.at(-1), /daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code&forecast_days=2/);
  const now = await W.weatherAnswer('weather in Delhi', {}, fake(routes));
  assert.match(now.message, /^Weather in Delhi, India: 25°C, clear sky/);
  calls.length = 0;
  await W.weatherAnswer('weather', { city: 'Pune' }, fake(routes));
  assert.match(calls[0], /name=Pune&/, 'the page city is used when none is said');
  calls.length = 0;
  await W.weatherAnswer('weather', { timeZone: 'Europe/London' }, fake(routes));
  assert.match(calls[0], /name=London&/, 'the zone city comes next');
  calls.length = 0;
  await W.weatherAnswer('weather', { timeZone: 'Asia/Kolkata', city: '<script>' }, fake(routes));
  assert.match(calls[0], /name=Hyderabad&/, 'a bad city is ignored; India keeps the Hyderabad default');
  calls.length = 0;
  const here = await W.weatherAnswer('weather tomorrow', { latitude: 17.4, longitude: 78.5 }, fake(routes));
  assert.equal(calls.length, 1, 'coordinates skip the place lookup');
  assert.match(here.message, /^Tomorrow in your location: /);
  const missing = await W.weatherAnswer('weather in Atlantis', {}, fake({ 'geocoding-api': { results: [] } }));
  assert.equal(missing.executed, false);

  // 3. Real server: the zone and language in the body reach the time tool; weather never invents a value offline.
  const srv = await startServer();
  try {
    const command = async (body) => (await (await fetch(`${srv.base}/api/command`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) })).json()).result;
    const london = await command({ text: 'what time is it', timeZone: 'Europe/London', language: 'en-GB' });
    assert.equal(london.timeZone, 'Europe/London');
    assert.match(london.message, /^It’s .*\(Europe\/London\)\.$/);
    assert.match((await command({ text: 'what time is it', timeZone: 'Asia/Kolkata', language: 'te' })).message, /^ఇప్పుడు సమయం/);
    assert.match((await command({ text: 'what time is it', timeZone: 'Bad/Zone' })).message, /\(IST\)\.$/);
    assert.match((await command({ text: 'set a timer for 2 minutes' })).message, /^Timer started for 2 minute/);
    const offline = await command({ text: 'weather tomorrow', timeZone: 'Europe/London' });
    assert.deepEqual([offline.executed, offline.unavailable], [false, true]);
  } finally { await srv.stop(); }

  // 4. The beta page redeems a key: POST /api/access/activate with { email, key }, and shows the server's message.
  const html = fs.readFileSync(path.join(__dirname, '..', 'beta.html'), 'utf8');
  assert.match(html, /<form id="activate-form"[^>]*>/);
  assert.match(html, /name="email" type="email"/);
  assert.match(html, /name="key" type="text"/);
  const inline = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)].map((m) => m[1]);
  assert.equal(inline.length, 1);
  assert.doesNotThrow(() => new Function(inline[0]), 'inline script parses');
  assert.doesNotMatch(html, /<script\s+src=/, 'no third-party scripts');
  async function submit(email, key, reply) {
    const sent = [];
    let onSubmit;
    const field = (value) => ({ value });
    const status = { textContent: '', className: '' };
    const button = { disabled: false };
    const form = { email: field(email), key: field(key), querySelector: () => button, addEventListener: (_, fn) => { onSubmit = fn; } };
    const document = { getElementById: (id) => (id === 'activate-form' ? form : status) };
    const fetchFake = async (url, init) => { sent.push({ url, body: JSON.parse(init.body) }); if (reply instanceof Error) throw reply; return { ok: reply.status === 200, status: reply.status, json: async () => reply.body }; };
    new Function('document', 'fetch', inline[0])(document, fetchFake);
    await onSubmit({ preventDefault() {} });
    return { sent, status, form, button };
  }
  const ok = await submit('me@example.com', 'JARVIS-ABC', { status: 200, body: { ok: true, message: 'Activated. The key has been used up.' } });
  assert.deepEqual(ok.sent, [{ url: 'https://jarvis-backend-s5xl.onrender.com/api/access/activate', body: { email: 'me@example.com', key: 'JARVIS-ABC' } }]);
  assert.match(ok.status.textContent, /^Activated\. The key has been used up\. me@example\.com is now marked as approved on the beta list\.$/);
  assert.equal(ok.status.className, 'activate-status ok');
  assert.equal(ok.form.key.value, '', 'a used key is cleared');
  assert.equal(ok.button.disabled, false);
  const used = await submit('me@example.com', 'JARVIS-OLD', { status: 403, body: { ok: false, message: 'That activation key is not valid or was already used.' } });
  assert.equal(used.status.textContent, 'That activation key is not valid or was already used.');
  assert.equal(used.status.className, 'activate-status err');
  assert.match((await submit('me@example.com', 'K', { status: 429, body: {} })).status.textContent, /Too many tries/);
  assert.match((await submit('me@example.com', 'K', new Error('offline'))).status.textContent, /Could not reach KALKI/);
  const bad = await submit('not-an-email', 'K', { status: 200, body: {} });
  assert.equal(bad.sent.length, 0, 'a bad email is not sent');
  assert.equal((await submit('me@example.com', '  ', { status: 200, body: {} })).sent.length, 0, 'an empty key is not sent');

  console.log('round 4 web fixes tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
