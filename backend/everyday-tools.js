const crypto = require('node:crypto');

const TOOL_REGISTRY = {
  time: { name: 'Time', kind: 'local', explicitOnly: true },
  weather: { name: 'Weather', kind: 'live', proxy: '/api/tools/weather', explicitOnly: true },
  timer: { name: 'Timer', kind: 'local', explicitOnly: true, notification: true },
  dice: { name: 'Dice / Coin', kind: 'local', explicitOnly: true },
  joke: { name: 'Joke', kind: 'local', explicitOnly: true },
  motivation: { name: 'Motivational quote', kind: 'local', explicitOnly: true },
  techNews: { name: 'Tech news', kind: 'live', proxy: '/api/tools/tech-news', explicitOnly: true },
  translate: { name: 'English → Telugu', kind: 'local', explicitOnly: true },
  currency: { name: 'INR conversion', kind: 'live', proxy: '/api/tools/currency', explicitOnly: true },
  meaning: { name: 'Word meaning', kind: 'live', proxy: '/api/tools/meaning', explicitOnly: true },
  password: { name: 'Strong password', kind: 'local', explicitOnly: true },
  wikipedia: { name: 'Wikipedia search', kind: 'live', proxy: '/api/tools/wikipedia', explicitOnly: true },
  openYouTube: { name: 'Open YouTube', kind: 'local', explicitOnly: true },
  openGoogle: { name: 'Open Google', kind: 'local', explicitOnly: true },
  youtubeSearch: { name: 'YouTube song search', kind: 'local', explicitOnly: true },
  bitcoin: { name: 'Bitcoin price', kind: 'live', proxy: '/api/tools/bitcoin', explicitOnly: true }
};

const jokes = ['Why did the developer go broke? Because they used up all their cache.','I told my computer I needed a break — now it won’t stop sending me vacation ads.'];
const quotes = ['Small steps every day become big results.','Your future self will thank you for starting today.'];
const QUERY_TOOLS = new Set(['time','weather','currency','meaning','wikipedia','bitcoin','techNews','translate']);
// "set a timer for 5 minutes": a timer with a length is clear on its own (same rule as frontend/command-router.js).
const TIMER_LENGTH = /\b\d+(?:\.\d+)?\s*(?:seconds?|secs?|minutes?|mins?|hours?|hrs?)\b/i;
function explicit(text, tool) { if (QUERY_TOOLS.has(tool) && String(text).trim().split(/\s+/).length <= 6) return true; if (tool === 'timer' && TIMER_LENGTH.test(text)) return true; return /\b(show|tell|give|check|search|find|open|start|roll|flip|toss|translate|convert|define|meaning|generate|play|launch|look|what|how|motivate|inspire)\b|చెప్పు|చూడు|తెరువు|చేయి|వెతుకు|పంపు/i.test(text); }
// "1 hour 30 minutes", "1h30m", "half an hour", "an hour and a half", "2 mins 10 secs": every part is added up.
const UNIT_SECONDS = (unit) => (/^h/i.test(unit) ? 3600 : /^m/i.test(unit) ? 60 : 1);
const TIMER_UNIT = '(hours?|hrs?|h|minutes?|mins?|min|m|seconds?|secs?|sec|s)(?![a-z])';
/** The timer length in seconds, or null when the words give none (then the tool asks "For how long?"). */
function secondsFrom(text) {
  let total = 0, found = false;
  const add = (seconds) => { total += seconds; found = true; return ' '; };
  const t = ` ${String(text).toLowerCase()} `
    .replace(/(\d+(?:\.\d+)?)\s*(hours?|hrs?|h|minutes?|mins?|min|m)\s+and\s+a\s+half(?![a-z])/g, (_, n, u) => add((Number(n) + 0.5) * UNIT_SECONDS(u)))
    .replace(/\b(?:an?|one)\s+(hour|minute)\s+and\s+a\s+half\b/g, (_, u) => add(1.5 * UNIT_SECONDS(u)))
    .replace(/\bhalf\s+(?:an?\s+)?(hour|minute)\b/g, (_, u) => add(0.5 * UNIT_SECONDS(u)))
    .replace(/\b(?:a\s+quarter\s+of\s+an?|quarter\s+of\s+an?)\s+hour\b/g, () => add(900))
    .replace(new RegExp(`(\\d+(?:\\.\\d+)?)\\s*${TIMER_UNIT}`, 'g'), (_, n, u) => add(Number(n) * UNIT_SECONDS(u)))
    .replace(/\b(?:an?|one)\s+(hour|minute|second)\b/g, (_, u) => add(UNIT_SECONDS(u)));
  if (!found || !t || !Number.isFinite(total)) return null;
  return Math.max(1, Math.round(total));
}
function extractAfter(text, patterns) { for (const p of patterns) { const m=text.match(p); if (m?.[1]) return m[1].trim().replace(/[?.!,]+$/,''); } return ''; }
// "translate thank you to telugu" -> "thank you"; "translate to telugu good morning" -> "good morning".
function translatePhrase(text) {
  return extractAfter(text,[/translate(?: this| the)?\s+(.+)/i,/english\s+(?:to|into)\s+telugu\s+(.+)/i])
    .replace(/^(?:(?:from\s+)?english\s+)?(?:in|into|to)\s+telugu(?:\s+language)?\s*:?\s+/i,'')
    .replace(/\s+(?:from\s+english\s+)?(?:in|into|to)\s+telugu(?:\s+language)?$/i,'')
    .replace(/^["“']+|["”']+$/g,'').trim();
}
// "time in London": the city's own time zone (Intl.DateTimeFormat). Unknown places go to the AI instead of a guess.
const CITY_ZONES = {
  london:'Europe/London', uk:'Europe/London', england:'Europe/London', dubai:'Asia/Dubai', 'abu dhabi':'Asia/Dubai', uae:'Asia/Dubai',
  'new york':'America/New_York', nyc:'America/New_York', washington:'America/New_York', boston:'America/New_York', toronto:'America/Toronto',
  chicago:'America/Chicago', dallas:'America/Chicago', houston:'America/Chicago', denver:'America/Denver', 'los angeles':'America/Los_Angeles',
  'san francisco':'America/Los_Angeles', seattle:'America/Los_Angeles', vancouver:'America/Vancouver', 'mexico city':'America/Mexico_City',
  'sao paulo':'America/Sao_Paulo', tokyo:'Asia/Tokyo', japan:'Asia/Tokyo', singapore:'Asia/Singapore', sydney:'Australia/Sydney',
  melbourne:'Australia/Melbourne', perth:'Australia/Perth', auckland:'Pacific/Auckland', paris:'Europe/Paris', france:'Europe/Paris',
  berlin:'Europe/Berlin', germany:'Europe/Berlin', amsterdam:'Europe/Amsterdam', rome:'Europe/Rome', madrid:'Europe/Madrid',
  zurich:'Europe/Zurich', istanbul:'Europe/Istanbul', moscow:'Europe/Moscow', cairo:'Africa/Cairo', nairobi:'Africa/Nairobi',
  johannesburg:'Africa/Johannesburg', lagos:'Africa/Lagos', riyadh:'Asia/Riyadh', jeddah:'Asia/Riyadh', doha:'Asia/Qatar', qatar:'Asia/Qatar',
  muscat:'Asia/Muscat', kuwait:'Asia/Kuwait', karachi:'Asia/Karachi', dhaka:'Asia/Dhaka', kathmandu:'Asia/Kathmandu', colombo:'Asia/Colombo',
  bangkok:'Asia/Bangkok', jakarta:'Asia/Jakarta', 'kuala lumpur':'Asia/Kuala_Lumpur', malaysia:'Asia/Kuala_Lumpur', manila:'Asia/Manila',
  'hong kong':'Asia/Hong_Kong', beijing:'Asia/Shanghai', shanghai:'Asia/Shanghai', china:'Asia/Shanghai', seoul:'Asia/Seoul', korea:'Asia/Seoul',
  india:'Asia/Kolkata', hyderabad:'Asia/Kolkata', delhi:'Asia/Kolkata', 'new delhi':'Asia/Kolkata', mumbai:'Asia/Kolkata', bangalore:'Asia/Kolkata',
  bengaluru:'Asia/Kolkata', chennai:'Asia/Kolkata', kolkata:'Asia/Kolkata', pune:'Asia/Kolkata', vijayawada:'Asia/Kolkata', visakhapatnam:'Asia/Kolkata', vizag:'Asia/Kolkata'
};
// Indian states and union territories all use India's one time zone.
const INDIA_REGIONS = ['andhra pradesh','arunachal pradesh','assam','bihar','chhattisgarh','goa','gujarat','haryana','himachal pradesh','jharkhand',
  'karnataka','kerala','madhya pradesh','maharashtra','manipur','meghalaya','mizoram','nagaland','odisha','orissa','punjab','rajasthan','sikkim',
  'tamil nadu','telangana','tripura','uttar pradesh','uttarakhand','west bengal','andaman and nicobar','andaman and nicobar islands','andaman',
  'chandigarh','dadra and nagar haveli','daman and diu','dadra and nagar haveli and daman and diu','lakshadweep','ladakh','jammu and kashmir',
  'jammu','kashmir','puducherry','pondicherry'];
// Zone "cities" that are everyday words: "what time is mass at christmas" is not Indian/Christmas.
const ZONE_WORDS = new Set(['christmas','easter','center','wake','midway','reunion','troll','casey','davis','palmer','knox','monticello','beulah','salem','marengo','petersburg','vevay','winamac','tell city','vincennes','new salem']);
let ZONE_CITIES = null;
/** "lisbon" -> "Europe/Lisbon", "ho chi minh" -> "Asia/Ho_Chi_Minh": the city part of every zone Intl knows, or null. */
function intlZoneFor(place) {
  if (!ZONE_CITIES) {
    ZONE_CITIES = new Map();
    const zones = typeof Intl.supportedValuesOf === 'function' ? Intl.supportedValuesOf('timeZone') : [];
    for (const zone of zones) {
      if (!zone.includes('/') || /^Etc\//.test(zone)) continue;
      const city = zone.split('/').pop().replace(/_/g, ' ').toLowerCase();
      if (!ZONE_CITIES.has(city) && !ZONE_WORDS.has(city)) ZONE_CITIES.set(city, zone);
    }
  }
  return ZONE_CITIES.get(place.replace(/_/g, ' ').replace(/\s+/g, ' ').trim().toLowerCase()) || null;
}
/** The zone for a place: the city list, an Indian state or territory, then the city part of any Intl zone. */
function zoneForPlace(place) {
  if (!place) return null;
  return CITY_ZONES[place] || (INDIA_REGIONS.includes(place) ? 'Asia/Kolkata' : null) || intlZoneFor(place);
}
/** The place asked about ("what time is it in New York?" -> "new york"), or ''. */
function timePlace(text) { return extractAfter(String(text), [/\btime\b.*?\b(?:in|at)\s+([A-Za-z][A-Za-z .'-]{1,40})/i]).toLowerCase().replace(/^the\s+/, '').replace(/\s+(?:now|right now|today|please|currently)$/, '').trim(); }
// The page sends its own time zone and language. A zone is used only if Intl knows it; Telugu only when asked for.
function validTimeZone(zone) {
  if (typeof zone !== 'string' || !zone || zone.length > 64) return null;
  try { new Intl.DateTimeFormat('en-US', { timeZone: zone }); return zone; } catch { return null; }
}
const wantsTelugu = (language) => typeof language === 'string' && language.trim().toLowerCase().startsWith('te');
function timeAnswer(text, now = new Date(), context = {}) {
  const place = timePlace(text);
  const zone = place ? zoneForPlace(place) : (validTimeZone(context.timeZone) || 'Asia/Kolkata');
  if (!zone) return { executed:false, tool:'time', needsAI:true, message:`I don’t know the time zone for “${place}” yet. Try a big city, for example: time in London.` };
  if (!place || place === 'india') {
    const clock = now.toLocaleTimeString('en-IN', { timeZone:zone, hour:'numeric', minute:'2-digit' });
    const label = zone === 'Asia/Kolkata' ? 'IST' : zone;
    return { executed:true, tool:'time', timeZone:zone, message: wantsTelugu(context.language) ? `ఇప్పుడు సమయం ${clock} (${label}).` : `It’s ${clock} (${label}).`, speak:true };
  }
  const clock = new Intl.DateTimeFormat('en-IN', { timeZone:zone, hour:'numeric', minute:'2-digit', weekday:'short' }).format(now);
  const name = place.replace(/\b\w/g, (c) => c.toUpperCase());
  return { executed:true, tool:'time', timeZone:zone, message:`Time in ${name}: ${clock} (${zone}).`, speak:true };
}
// "a password of 12 characters", "16 character password", "password length 24": 1-3 digits, kept between 8 and 64.
function passwordLength(text) {
  const n = extractAfter(String(text), [/\b(\d{1,3})\s*-?\s*(?:char(?:acter)?s?|digits?|letters?|symbols?|long)\b/i, /\b(?:length|len)\s*(?:of\s*|=\s*|:\s*)?(\d{1,3})\b/i, /\bpassword\s+(?:of\s+|with\s+)?(\d{1,3})\b/i]);
  return n ? Math.min(64, Math.max(8, Number(n))) : 20;
}
// Currency: any common 3-letter ISO code, plus everyday words ("100 dollars in rupees").
const CURRENCY_WORDS = { dollar:'USD', dollars:'USD', usd:'USD', buck:'USD', bucks:'USD', rupee:'INR', rupees:'INR', rs:'INR', inr:'INR', euro:'EUR', euros:'EUR',
  pound:'GBP', pounds:'GBP', sterling:'GBP', dirham:'AED', dirhams:'AED', yen:'JPY', yuan:'CNY', renminbi:'CNY', riyal:'SAR', riyals:'SAR', ringgit:'MYR',
  'singapore dollar':'SGD', 'singapore dollars':'SGD', 'australian dollar':'AUD', 'australian dollars':'AUD', 'canadian dollar':'CAD', 'canadian dollars':'CAD' };
const ISO_CODES = new Set('USD INR EUR GBP AED JPY CNY SAR MYR SGD AUD CAD CHF NZD HKD KRW THB IDR PHP ZAR BRL MXN SEK NOK DKK PLN CZK HUF RON BGN TRY ILS ISK QAR OMR KWD BHD PKR BDT LKR NPR'.split(' '));
const CURRENCY_TERM = "(?:(?:singapore|australian|canadian)\\s+dollars?|dollars?|bucks?|rupees?|rs\\.?|euros?|pounds?|sterling|dirhams?|yen|yuan|renminbi|riyals?|ringgit|[a-z]{3})";
const CURRENCY_PAIR = new RegExp(`(\\d[\\d,]*(?:\\.\\d+)?)\\s*(${CURRENCY_TERM})\\s+(?:to|in|into|=)\\s+(${CURRENCY_TERM})\\b`, 'i');
function currencyCode(word) { const w = String(word).toLowerCase().replace(/\.$/, '').replace(/\s+/g, ' '); return CURRENCY_WORDS[w] || (ISO_CODES.has(w.toUpperCase()) ? w.toUpperCase() : null); }
/** { amount, from, to } or null: "convert 100 usd to jpy", "how much is 100 dollars in rupees". */
function parseCurrency(text) {
  const m = String(text).match(CURRENCY_PAIR); if (!m) return null;
  const amount = Number(m[1].replace(/,/g, '')), from = currencyCode(m[2]), to = currencyCode(m[3]);
  return from && to && Number.isFinite(amount) && amount > 0 && amount < 1e12 ? { amount, from, to } : null;
}
function timerMessage(seconds, language) {
  // "5 minute(s)" as before; a length with hours or leftover seconds says each part ("1 hour 30 minutes").
  const h = Math.floor(seconds / 3600), m = Math.floor((seconds % 3600) / 60), s = seconds % 60, n = (v, w) => `${v} ${w}${v === 1 ? '' : 's'}`;
  const length = seconds < 60 ? `${seconds} seconds` : !h && !s ? `${m} minute(s)` : [h && n(h, 'hour'), m && n(m, 'minute'), s && n(s, 'second')].filter(Boolean).join(' ');
  return wantsTelugu(language) ? `Timer ${length}కి start చేశాను. పూర్తయ్యాక notification/voice result ఇస్తాను.` : `Timer started for ${length}. I’ll let you know when it’s done.`;
}
function makePassword(length=20) { const chars='ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%^&*_-+='; let out=''; const bytes=crypto.randomBytes(length); for(let i=0;i<length;i++) out+=chars[bytes[i]%chars.length]; return out; }
function runLocalTool(tool, text, context = {}) {
  const now = new Date();
  if (tool==='time') return timeAnswer(text, now, context);
  if (tool==='timer') {
    const seconds=secondsFrom(text);
    // No length said: ask instead of quietly starting a 1-minute timer.
    if (!seconds) return {executed:false,tool,needsLength:true,message:wantsTelugu(context.language)?'ఎంత సేపు? For how long?':'For how long?',speak:true};
    // Same 24-hour cap as frontend/automation.js; a longer browser timer would overflow setTimeout and fire at once.
    if (seconds > 86400) return {executed:false,tool,message:'Timers can be at most 24 hours.',speak:true};
    return {executed:true,tool,seconds,message:timerMessage(seconds,context.language),notify:true,speak:true};
  }
  if (tool==='dice') { const coin=/coin|head|tail|నాణెం/i.test(text); const value=coin?(crypto.randomInt(2)?'Heads':'Tails'):String(crypto.randomInt(1,7)); return {executed:true,tool,message:coin?`Coin flip result: ${value}.`:`Dice result: ${value}.`,speak:true}; }
  if (tool==='joke') return {executed:true,tool,message:jokes[crypto.randomInt(jokes.length)],speak:true};
  if (tool==='motivation') return {executed:true,tool,message:quotes[crypto.randomInt(quotes.length)],speak:true};
  if (tool==='password') { const password=makePassword(passwordLength(text)); return {executed:true,tool,message:`Strong password generated (not stored): ${password}`}; }
  if (tool==='translate') { const phrase=translatePhrase(text); return {executed:false,tool,needsAI:true,message:phrase?`English → Telugu translation requested for: “${phrase}”. Translation provider is unavailable in this backend; no translation invented.`:'Please provide the English sentence to translate.'}; }
  if (tool==='openYouTube') return {executed:true,tool,url:'https://www.youtube.com/',message:'YouTube ready to open. No video was played automatically.'};
  if (tool==='openGoogle') return {executed:true,tool,url:'https://www.google.com/',message:'Google ready to open.'};
  if (tool==='youtubeSearch') { const q=extractAfter(text,[/(?:play|search)\s+(?:for\s+)?(?:the\s+)?(?:song\s+)?(.+?)\s+(?:on|in)\s+youtube\b/i,/(?:youtube|song|search)\s+(?:song\s+)?(?:for\s+)?(.+)/i]); return {executed:true,tool,url:`https://www.youtube.com/results?search_query=${encodeURIComponent(q||'')}`,message:q?`YouTube song search ready for “${q}”. Nothing was auto-played.`:'Tell me the song or artist to search.',openOnly:true}; }
}
// Each tool answers only a clear ask, so ordinary questions ("how much time does it take to boil an egg",
// "tell me a funny story") go to the AI. frontend/command-router.js has the same rules.
const EVERYDAY_RULES = [
  ['time', /\bwhat\s+time\s+is\s+it\b|\bwhat(?:'s|\s+is)\s+(?:the\s+)?(?:current\s+|local\s+)?time\b(?!\s+(?:difference|zone|complexity|travel))|\b(?:current|local)\s+time\b|^\s*(?:(?:the|tell\s+me\s+the)\s+)?time(?:\s+(?:now|right\s+now|please|(?:in|at)\s+[a-z][a-z .'-]*))?\s*[?.!]*$|\btell\s+(?:me\s+)?the\s+time\b|\btime\s+(?:is\s+it\s+)?now\b|\bsamayam\b|సమయం|\btime\s+ent(?:h)?a\b|\bkitne\s+baje\b|టైం\s*ఎంత|టైమ్\s*ఎంత|कितने\s*बजे/i],
  ['weather', /\b(?:weather|varsham|mausam|vathavaranam|vatavaranam)\b|వాతావరణం|मौसम|\btemperature\s+(?:in|at|outside|today|now|right\s+now)\b|\b(?:current|today'?s|outside)\s+temperature\b/i],
  ['timer', /\b(timer|alarm|countdown)\b/i],
  ['dice', /\b(?:roll|throw)\s+(?:a\s+|the\s+|two\s+|2\s+)?(?:dice|die)\b|\bdice\s+roll\b|^\s*(?:roll\s+)?dice\s*[?.!]*$|\b(?:flip|toss)\s+(?:a\s+|the\s+)?coin\b|\bcoin\s+(?:flip|toss)\b|\bheads\s+or\s+tails\b|నాణెం/i],
  ['joke', /\b(?:tell|give|say|crack|share)\s+(?:me\s+|us\s+)?(?:a\s+|another\s+|one\s+more\s+|some\s+)?(?:funny\s+|good\s+|short\s+|silly\s+)?jokes?\b|\bjoke\s+(?:please|cheppu)\b|^\s*(?:any\s+|a\s+)?jokes?\s*(?:please)?\s*[?.!]*$|\bmake\s+me\s+laugh\b/i],
  ['motivation', /\b(?:motivate|inspire)\s+me\b|\b(?:give|tell|share|send)\s+(?:me\s+)?(?:a\s+|some\s+)?(?:motivation(?:al)?|inspiration(?:al)?|inspiring)(?:\s+(?:quotes?|lines?|thoughts?|words?))?\b|\b(?:motivational|inspirational)\s+quotes?\b|\bquote\s+of\s+the\s+day\b|^\s*(?:some\s+)?motivation\s*(?:please)?\s*[?.!]*$/i],
  ['techNews', /\b(tech news|technology news|ai news)\b/i],
  ['translate', /\b(translate|translation|telugu lo)\b/i],
  ['currency', new RegExp(`\\bexchange\\s+rates?\\b|\\bcurrency\\s+(?:rate|converter|conversion)\\b|${CURRENCY_PAIR.source}`, 'i')],
  ['meaning', /\b(meaning|define|dictionary)\b/i],
  ['password', /\b(?:generate|create|make|give|suggest)\b.*\bpassword\b|\b(?:strong|random|secure)\s+password\b|\bpassword\s+generator\b/i],
  ['wikipedia', /\b(wikipedia|wiki)\b/i],
  ['openYouTube', /\b(open|launch)\s+(youtube|yt)\b/i],
  ['openGoogle', /\b(open|launch)\s+(google)\b/i],
  ['youtubeSearch', /\byoutube\b.*\b(song|search|play)\b|\b(play|search)\b.*\b(on|in)\s+youtube\b/i],
  ['bitcoin', /\b(bitcoin|btc)\b/i]
];
function detectEverydayTool(text='') {
  const hit = EVERYDAY_RULES.find(([tool, rule]) => rule.test(text) && (tool !== 'currency' || /exchange\s+rate|currency/i.test(text) || parseCurrency(text)));
  return hit ? hit[0] : null;
}
module.exports = { TOOL_REGISTRY, detectEverydayTool, runLocalTool, explicit, extractAfter, translatePhrase, parseCurrency, passwordLength, timeAnswer, CITY_ZONES, validTimeZone, wantsTelugu, secondsFrom, zoneForPlace };
