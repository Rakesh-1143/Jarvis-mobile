const assert = require('node:assert/strict');
const D = require('../backend/morning-digest.js');

// A fake internet: Open-Meteo and Hacker News answers, no real network.
function fakeFetch(routes) {
  return async (url) => {
    const hit = Object.keys(routes).find((k) => url.includes(k));
    if (!hit) return { ok: false, status: 404, json: async () => ({}) };
    const body = typeof routes[hit] === 'function' ? routes[hit](url) : routes[hit];
    return { ok: true, status: 200, json: async () => body };
  };
}
const web = fakeFetch({
  'geocoding-api.open-meteo.com': { results: [{ name: 'Hyderabad', latitude: 17.4, longitude: 78.5 }] },
  'api.open-meteo.com/v1/forecast': { current: { temperature_2m: 24.4, weather_code: 2 }, daily: { temperature_2m_max: [31.2], temperature_2m_min: [21.6], precipitation_probability_max: [40] } },
  'topstories.json': [1, 2, 3, 4, 5, 6],
  '/v0/item/': (url) => { const id = Number(url.match(/item\/(\d+)/)[1]); return { id, title: `Story ${id}`, url: `https://news.example/${id}` }; }
});
const launches = async () => [{ source: 'Anthropic', title: 'New model', link: 'https://anthropic.example/news', date: '2026-11-30T01:00:00.000Z' }];
const now = new Date('2026-11-30T01:30:00Z');

(async () => {
  assert.equal(D.weatherWord(0), 'clear sky');
  assert.equal(D.weatherWord(95), 'thunderstorm');
  assert.equal(await D.weatherLine('Hyderabad', web), 'Hyderabad: 24°C now, partly cloudy. High 31°C, low 22°C, 40% chance of rain.');
  assert.equal((await D.techHeadlines(3, web)).length, 3);

  // Full digest: all three sections, in IST, from real values only.
  const full = await D.buildMorningDigest({ fetchImpl: web, collect: launches, now });
  assert.match(full.text, /^☀️ KALKI morning digest · Monday(?:,)? 30 November/);
  assert.match(full.text, /🌤 Weather\nHyderabad: 24°C now/);
  assert.match(full.text, /1\. Anthropic: New model\n   https:\/\/anthropic\.example\/news/);
  assert.match(full.text, /📰 Top tech news\n1\. Story 1\n2\. Story 2/);
  assert.deepEqual(full.missing, []);
  assert.deepEqual(full.counts, { aiLaunches: 1, headlines: 5 });

  // Dead sources are reported as unavailable, never invented.
  const offline = await D.buildMorningDigest({ fetchImpl: async () => { throw new Error('offline'); }, collect: async () => { throw new Error('offline'); }, now });
  assert.deepEqual(offline.missing, ['weather', 'AI launches', 'tech news']);
  assert.doesNotMatch(offline.text, /°C/);

  // AI-only digest (the /daily-ai-launch route) and the "nothing new" wording.
  const aiOnly = await D.buildMorningDigest({ sections: ['ai'], fetchImpl: web, collect: async () => [], now });
  assert.match(aiOnly.text, /No new posts/);
  assert.doesNotMatch(aiOnly.text, /Weather|tech news/);

  // Very long digests are cut to fit one Telegram message.
  const many = async () => Array.from({ length: 6 }, (_, i) => ({ source: 'X', title: 'T'.repeat(900), link: `https://x/${i}` }));
  assert.ok((await D.buildMorningDigest({ sections: ['ai'], collect: many, now })).text.length <= 4000);

  // Delivery: only to the owner's own chats, only when set up.
  const sent = [];
  const telegram = { configured: () => true, send: async (chat, text) => sent.push([chat, text]) };
  assert.deepEqual(await D.deliver('hi', { env: {}, telegram }), []);
  assert.deepEqual(await D.deliver('hi', { env: { TELEGRAM_CHAT_ID: '42' }, telegram }), [{ channel: 'telegram', sent: true }]);
  assert.deepEqual(sent, [['42', 'hi']]);
  const failing = { configured: () => true, send: async () => { throw new Error('Telegram sendMessage failed: Forbidden'); } };
  assert.deepEqual(await D.deliver('hi', { env: { TELEGRAM_CHAT_ID: '42' }, telegram: failing }), [{ channel: 'telegram', sent: false, reason: 'Telegram sendMessage failed: Forbidden' }]);
  const wa = [];
  const waEnv = { WPP_BRIDGE_URL: 'https://bridge', WPP_BRIDGE_TOKEN: 't', WPP_SELF_CHAT_ID: 'me@c.us' };
  assert.deepEqual(await D.deliver('hi', { env: waEnv, whatsappSend: async (to, text) => wa.push([to, text]) }), [{ channel: 'whatsapp', sent: true }]);
  assert.deepEqual(wa, [['me@c.us', 'hi']]);
  console.log('morning digest tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
