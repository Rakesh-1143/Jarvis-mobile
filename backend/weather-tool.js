'use strict';
// Weather from Open-Meteo (free, no API key). "weather tomorrow" uses a 2-day forecast and answers with tomorrow's
// high, low and chance of rain. The place is, in order: a place in the words, a city or coordinates the page sent,
// the city of the page's time zone, then Hyderabad. The page never asks for location permission for this.
const { weatherWord } = require('./morning-digest');
const { validTimeZone } = require('./everyday-tools');

const wantsTomorrow = (text) => /\btomorrow\b|\brepu\b|రేపు/i.test(String(text));
// Times of day and spans of days are when, not where: "weather at night", "rain in the afternoon", "for next week".
const WHEN_WORDS = /(?:^|\s)(?:(?:in|at|for|during|over|by|on|through)\s+)?(?:(?:the|this|next|coming|tomorrow|today|rest of the)\s+)*(?:\d+\s+)?(?:week\s?ends?|weeks?|months?|mornings?|afternoons?|evenings?|nights?|noon|midnight|days?|hours?)(?=\s|$)/giu;
// Words around "weather" that are not a place: "what's the weather like today", "Delhi weather forecast".
const FILLER = new Set(('what whats how hows is are was will be it its the a an today todays tomorrow tomorrows tonight like forecast current '
  + 'currently now right live local here there this outside tell me my show check give get please report update updates info details condition '
  + 'conditions and of about in at for on to going rain weather temperature hey hi ok okay kalki jarvis do you know can could say').split(' '));
// Words that show the sentence is about the weather itself, not a place: "why is the weather so bad", "is the weather nice".
const NOT_PLACE = new Set(('why when where which who whose i im we you he she they us them our your his her their these those so very too '
  + 'really much more less such same nice good bad great lovely terrible awful horrible beautiful perfect pleasant gloomy crazy weird hot cold '
  + 'warm cool humid dry wet sunny rainy cloudy windy stormy snowy foggy love hate likes feel feels feeling looks looking look seems seem '
  + 'not no any some all just also still even than then if but or because space app apps widget channel news map radar station alert alerts '
  + 'search find open launch play set turn start stop call text send share note remind add message whatsapp email '
  + 'city town area place location home village').split(' '));
/** "Delhi weather" -> "Delhi"; "weather mumbai today" -> "mumbai": the words before "weather", or after it, without filler.
 *  Words on both sides, or a word that can't be part of a place name, mean no place was said. */
function placeAroundWeather(t) {
  const parts = t.split(/(?:^|\s)(?:weather|temperature|varsham)(?=\s|$)/iu);
  if (parts.length < 2) return '';
  const plain = (w) => w.toLowerCase().replace(/'s$/, '').replace(/['.]/g, '');
  const keep = (words) => words.split(/\s+/).filter((w) => /^\p{L}[\p{L}.'-]*$/u.test(w) && !FILLER.has(plain(w))).map((w) => w.replace(/'s$/i, ''));
  const before = keep(parts[0]), after = keep(parts.slice(1).join(' '));
  if (before.length && after.length) return '';
  const words = before.length ? before : after;
  if (!words.length || words.length > 4 || words.some((w) => NOT_PLACE.has(plain(w)))) return '';
  const place = words.join(' ');
  return place.length <= 60 ? place : '';
}
/** "weather in Delhi tomorrow" -> "Delhi"; "weather for tomorrow in new york" -> "new york"; "weather in São Paulo" -> "São Paulo";
 *  "Delhi weather" -> "Delhi"; "weather mumbai" -> "mumbai"; or ''. */
function weatherPlace(text) {
  const t = ` ${String(text).replace(/[’‘]/g, "'").replace(/[?.!,]+/g, ' ')} `.replace(/\bat the moment\b/gi, ' ').replace(WHEN_WORDS, ' ')
    .replace(/(?:^|\s)(?:tomorrow|today|tonight|right now|now|please|repu|later|currently)(?=\s|$)/giu, ' ').replace(/\s+/g, ' ');
  const m = t.match(/(?:^|\s)(?:in|at|for)\s+(\p{L}[\p{L} .'-]{0,60})/iu);
  return m ? m[1].replace(/^(?:(?:in|at|for)\s+)+/iu, '').replace(/\s+(?:in|at|for)$/iu, '').trim() : placeAroundWeather(t);
}
const cleanCity = (city) => (typeof city === 'string' && /^[\p{L}][\p{L} .'-]{0,59}$/u.test(city.trim()) ? city.trim() : '');
function sentCoordinates(context) {
  const latitude = Number(context.latitude), longitude = Number(context.longitude);
  if (context.latitude == null || context.longitude == null || !Number.isFinite(latitude) || !Number.isFinite(longitude)) return null;
  return Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180 ? { latitude, longitude } : null;
}
/** "Europe/London" -> "London"; India's zone keeps the Hyderabad default. */
function zoneCity(timeZone) {
  const zone = validTimeZone(timeZone);
  if (!zone || zone === 'Asia/Kolkata' || zone === 'Asia/Calcutta' || !zone.includes('/') || /^Etc\//.test(zone)) return '';
  return zone.split('/').pop().replace(/_/g, ' ');
}
async function getJson(fetchImpl, url) { const r = await fetchImpl(url); if (!r.ok) throw new Error('provider unavailable'); return r.json(); }

async function weatherAnswer(text, context = {}, fetchImpl = (...args) => globalThis.fetch(...args)) {
  const tool = 'weather', tomorrow = wantsTomorrow(text), said = weatherPlace(text);
  let loc = !said ? sentCoordinates(context) : null;
  if (loc) loc.name = 'your location';
  else {
    const place = said || cleanCity(context.city) || zoneCity(context.timeZone) || 'Hyderabad';
    const g = await getJson(fetchImpl, `https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(place)}&count=1&language=en&format=json`);
    loc = g?.results?.[0];
    if (!loc) return { executed: false, tool, message: `I could not find a place called “${place}”. Try: weather in Hyderabad.` };
  }
  const where = `${loc.name}${loc.country ? ', ' + loc.country : ''}`;
  const base = `https://api.open-meteo.com/v1/forecast?latitude=${loc.latitude}&longitude=${loc.longitude}&timezone=auto`;
  if (tomorrow) {
    const d = (await getJson(fetchImpl, `${base}&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code&forecast_days=2`))?.daily;
    const hi = d?.temperature_2m_max?.[1], lo = d?.temperature_2m_min?.[1], rain = d?.precipitation_probability_max?.[1], code = d?.weather_code?.[1];
    if (typeof hi !== 'number' || typeof lo !== 'number') throw new Error('value unavailable');
    const parts = [`high ${Math.round(hi)}°C`, `low ${Math.round(lo)}°C`];
    if (typeof code === 'number') parts.push(weatherWord(code));
    if (typeof rain === 'number') parts.push(`${rain}% chance of rain`);
    return { executed: true, tool, speak: true, source: 'Open-Meteo', day: 'tomorrow', message: `Tomorrow in ${where}: ${parts.join(', ')}.` };
  }
  const c = (await getJson(fetchImpl, `${base}&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m`))?.current;
  if (typeof c?.temperature_2m !== 'number') throw new Error('value unavailable');
  return { executed: true, tool, speak: true, source: 'Open-Meteo', message: `Weather in ${where}: ${Math.round(c.temperature_2m)}°C, ${weatherWord(c.weather_code)}, humidity ${c.relative_humidity_2m}%, wind ${Math.round(c.wind_speed_10m)} km/h.` };
}

module.exports = { weatherAnswer, weatherPlace, wantsTomorrow, zoneCity, sentCoordinates };
