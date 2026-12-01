'use strict';
// Morning digest: a short daily message with the weather, new AI launches and top tech news,
// delivered to YOUR OWN Telegram chat (TELEGRAM_CHAT_ID) and/or your own WhatsApp self chat
// (WPP_SELF_CHAT_ID through the private bridge). It never messages anyone else.
// It runs only when the protected /api/automation/* route is called with the server token
// (the daily GitHub workflow does that once a day). All sources are free and need no API key.
const { collectPublicLaunches } = require('./ai-launch-updates');

const TELEGRAM_LIMIT = 4000; // Telegram allows 4096 characters; keep a margin.
const SECTIONS = ['weather', 'ai', 'tech'];

function weatherWord(code) {
  const n = Number(code);
  if (n === 0) return 'clear sky'; if (n <= 3) return 'partly cloudy'; if (n === 45 || n === 48) return 'foggy';
  if (n >= 51 && n <= 57) return 'drizzle'; if (n >= 61 && n <= 67) return 'rain'; if (n >= 71 && n <= 77) return 'snow';
  if (n >= 80 && n <= 82) return 'rain showers'; if (n >= 95) return 'thunderstorm'; return 'mixed weather';
}

async function getJson(fetchImpl, url) {
  const r = await fetchImpl(url, { headers: { 'user-agent': 'KALKI-morning-digest/1.0' } });
  if (!r.ok) throw new Error(`HTTP ${r.status}`);
  return r.json();
}

/** "Hyderabad: 24°C now, partly cloudy. High 31°C, low 22°C, 40% chance of rain." or null. */
async function weatherLine(city, fetchImpl = globalThis.fetch) {
  const g = await getJson(fetchImpl, `https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(city)}&count=1&language=en&format=json`);
  const loc = g && g.results && g.results[0];
  if (!loc) return null;
  const w = await getJson(fetchImpl, `https://api.open-meteo.com/v1/forecast?latitude=${loc.latitude}&longitude=${loc.longitude}&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=1`);
  const c = w && w.current, d = w && w.daily;
  if (!c || typeof c.temperature_2m !== 'number') return null;
  const line = `${loc.name}: ${Math.round(c.temperature_2m)}°C now, ${weatherWord(c.weather_code)}.`;
  const hi = d && d.temperature_2m_max && d.temperature_2m_max[0], lo = d && d.temperature_2m_min && d.temperature_2m_min[0];
  const rain = d && d.precipitation_probability_max && d.precipitation_probability_max[0];
  const extra = [];
  if (typeof hi === 'number' && typeof lo === 'number') extra.push(`High ${Math.round(hi)}°C, low ${Math.round(lo)}°C`);
  if (typeof rain === 'number') extra.push(`${rain}% chance of rain`);
  return extra.length ? `${line} ${extra.join(', ')}.` : line;
}

/** Top Hacker News stories as [{title, url}]. */
async function techHeadlines(count = 5, fetchImpl = globalThis.fetch) {
  const ids = ((await getJson(fetchImpl, 'https://hacker-news.firebaseio.com/v0/topstories.json')) || []).slice(0, count);
  const items = await Promise.all(ids.map((id) => getJson(fetchImpl, `https://hacker-news.firebaseio.com/v0/item/${id}.json`).catch(() => null)));
  return items.filter((x) => x && x.title).map((x) => ({ title: x.title, url: x.url || `https://news.ycombinator.com/item?id=${x.id}` }));
}

function dateLine(now, timeZone) {
  try { return new Intl.DateTimeFormat('en-IN', { weekday: 'long', day: 'numeric', month: 'long', timeZone }).format(now); }
  catch (_) { return now.toDateString(); }
}

/** Builds the message text. Each section fails on its own: a dead source is skipped, never invented. */
async function buildMorningDigest({
  city = process.env.DIGEST_CITY || 'Hyderabad',
  timeZone = process.env.DIGEST_TIMEZONE || 'Asia/Kolkata',
  sections = SECTIONS,
  fetchImpl = globalThis.fetch,
  collect = collectPublicLaunches,
  now = new Date()
} = {}) {
  const want = new Set(sections);
  const [weather, launches, headlines] = await Promise.all([
    want.has('weather') ? weatherLine(city, fetchImpl).catch(() => null) : null,
    want.has('ai') ? collect().catch(() => null) : null,
    want.has('tech') ? techHeadlines(5, fetchImpl).catch(() => null) : null
  ]);
  const parts = [`☀️ KALKI morning digest · ${dateLine(now, timeZone)}`];
  const missing = [];
  if (want.has('weather')) { if (weather) parts.push(`🌤 Weather\n${weather}`); else missing.push('weather'); }
  if (want.has('ai')) {
    if (launches === null) missing.push('AI launches');
    else if (!launches.length) parts.push('🤖 AI launches (last 24 h)\nNo new posts from OpenAI, Google AI, Anthropic or Hugging Face.');
    else parts.push(`🤖 AI launches (last 24 h)\n${launches.slice(0, 6).map((x, i) => `${i + 1}. ${x.source}: ${x.title}\n   ${x.link}`).join('\n')}`);
  }
  if (want.has('tech')) {
    if (headlines && headlines.length) parts.push(`📰 Top tech news\n${headlines.map((x, i) => `${i + 1}. ${x.title}`).join('\n')}`);
    else missing.push('tech news');
  }
  if (missing.length) parts.push(`(Not available right now: ${missing.join(', ')}.)`);
  let text = parts.join('\n\n');
  if (text.length > TELEGRAM_LIMIT) text = `${text.slice(0, TELEGRAM_LIMIT - 1)}…`;
  return { text, generatedAt: now.toISOString(), city, sections: [...want], counts: { aiLaunches: launches ? launches.length : null, headlines: headlines ? headlines.length : null }, missing };
}

/**
 * Sends `text` to the owner's own chats only. `telegram` is ./telegram; `whatsappSend(recipient, text)` posts to the bridge.
 * Returns [{channel, sent, reason?}]; an empty list means no channel is set up.
 */
async function deliver(text, { env = process.env, telegram, whatsappSend } = {}) {
  const out = [];
  if (telegram && telegram.configured() && env.TELEGRAM_CHAT_ID) {
    try { await telegram.send(env.TELEGRAM_CHAT_ID, text); out.push({ channel: 'telegram', sent: true }); }
    catch (error) { out.push({ channel: 'telegram', sent: false, reason: error.message }); }
  }
  if (whatsappSend && env.WPP_BRIDGE_URL && env.WPP_BRIDGE_TOKEN && env.WPP_SELF_CHAT_ID) {
    try { await whatsappSend(env.WPP_SELF_CHAT_ID, text); out.push({ channel: 'whatsapp', sent: true }); }
    catch (error) { out.push({ channel: 'whatsapp', sent: false, reason: error.message }); }
  }
  return out;
}

module.exports = { SECTIONS, weatherWord, weatherLine, techHeadlines, buildMorningDigest, deliver };
