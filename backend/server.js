const http = require('node:http');
const crypto = require('node:crypto');
const { URL } = require('node:url');
const SKILLS = require('./skills');
const GOOGLE = require('./google-oauth');
const { cachedDailyYouTubeAnalytics, summarizeReport: summarizeYouTube } = require('./youtube-analytics');
const { buildDailyAiLaunchUpdate } = require('./ai-launch-updates');
const { SKILL_HANDLERS, handleSkill } = require('./zapia-skills');
const { TOOL_REGISTRY, detectEverydayTool, runLocalTool, explicit: everydayExplicit, extractAfter, parseCurrency } = require('./everyday-tools');
const ADVANCED = require('./advanced-intelligence');
const INTERACTION = require('./interaction-brain');
const GOOGLE_DATA = require('./google-data');
const PERSONAL = require('./personal-connectors');
const TELEGRAM = require('./telegram');
const DIGEST = require('./morning-digest');
const { weatherAnswer } = require('./weather-tool');
const { wikipediaAnswer } = require('./wikipedia-tool');
const RELIABILITY = require('./reliability');
const { createAdminRoutes } = require('./admin-routes');
const { createSafeCache } = require('./safe-cache');
const { createAuthGuard } = require('./auth-guard');
const { createRateLimiter, limitFromEnv } = require('./rate-limiter');
const ACCESS = require('./auth-entitlements');
const { version: VERSION } = require('./package.json');

// Every outbound call gives up after 10 s, so a slow provider can't hang the server.
RELIABILITY.installFetchTimeout();
let keepAlive = { state: { enabled: false } };

const PORT = Number(process.env.PORT || 8787);
const API_TOKEN = process.env.JARVIS_API_TOKEN || '';
// Browsers may call this API only from these sites (comma-separated). Defaults to the app's own GitHub Pages site,
// never to every website. Set ALLOWED_ORIGIN='*' only for local experiments.
const DEFAULT_ORIGIN = 'https://rakesh-1143.github.io';
const ALLOWED_ORIGINS = (process.env.ALLOWED_ORIGIN || DEFAULT_ORIGIN).split(',').map((o) => o.trim().replace(/\/+$/, '')).filter(Boolean);
const WPP_BRIDGE_URL = process.env.WPP_BRIDGE_URL || '';
const WPP_BRIDGE_TOKEN = process.env.WPP_BRIDGE_TOKEN || '';
// Only the SHA-256 of each activation key is kept: in Render Key Value (Redis) when REDIS_URL is set, so keys
// survive restarts; otherwise in memory.
const TOKEN_STORE = require('./token-storage');
const ACTIVATION_KEY = 'access:activation-keys';
const activationKeyHashes = new Set();
let activationKeysLoaded = false;
/** Reads the saved key hashes. Throws if Redis is configured but unreachable, so a hiccup never wipes the list. */
async function loadActivationKeys() {
  const saved = await TOKEN_STORE.getStrict(ACTIVATION_KEY);
  let list = [];
  try { list = JSON.parse(saved || '[]'); } catch (e) { console.error('Saved activation keys are corrupt and are ignored:', e.message); }
  for (const h of Array.isArray(list) ? list : []) if (/^[a-f0-9]{64}$/.test(h)) activationKeyHashes.add(h);
  activationKeysLoaded = true;
}
loadActivationKeys().catch((e) => console.error('Activation keys could not be read yet:', e.message));
const sha256 = (s) => crypto.createHash('sha256').update(String(s)).digest('hex');
// No code uses a YouTube, search, Outlook or Slack credential yet, so these never show as connected, whatever is set.
const NOT_BUILT = { youtube: 'KALKI has no YouTube account connector yet. "Search YouTube for …" opens the results page instead.',
  webSearch: 'KALKI has no web search connector yet. "Search the web for …" opens Google results instead.',
  outlook: 'An Outlook connector is not built yet. Gmail works through Google sign-in.',
  slack: 'A Slack connector is not built yet.' };
const notBuiltStatus = () => ({ status: 'not_connected', available: false, reason: 'not_implemented', lastVerifiedAt: null });
async function googleStatus(name) {
  try {
    if (!(await GOOGLE.secureTokenStore.get(name))) return { status: 'not_connected', lastVerifiedAt: null };
    const meta = await GOOGLE.secureTokenStore.metadata(name);
    return { status: meta && meta.status !== 'pending' ? meta.status : 'connected', lastVerifiedAt: (meta && meta.lastVerifiedAt) || null };
  } catch (e) { console.error(`${name} status could not be read:`, e.message); return { status: 'error', lastVerifiedAt: null }; }
}
async function connectorStatus() {
  const providers = {
    whatsapp: Boolean(WPP_BRIDGE_URL && WPP_BRIDGE_TOKEN),
    telegram: PERSONAL.configured.telegram(),
    notion: PERSONAL.configured.notion()
  };
  for (const name of Object.keys(NOT_BUILT)) providers[name] = notBuiltStatus();
  for (const name of Object.keys(GOOGLE.PROVIDERS)) providers[name] = await googleStatus(name);
  return providers;
}
const googleConfigured = () => ['GOOGLE_CLIENT_ID', 'GOOGLE_CLIENT_SECRET', 'GOOGLE_REDIRECT_URI', 'GOOGLE_OAUTH_STATE_SECRET', 'GOOGLE_TOKEN_ENCRYPTION_KEY'].every((k) => Boolean(process.env[k]));
const VERIFY_MESSAGES = { connected: 'Verified just now with a read-only check. Nothing was changed.', expired: 'The Google sign-in has expired. Tap Connect securely to sign in again.',
  error: 'Google did not confirm the connection right now. Try again shortly.', not_connected: 'Not connected yet. Tap Connect securely to sign in with Google.' };
/** Refreshes the saved Google token if needed, then makes a read-only check. Never returns the token. */
async function verifyGoogle(name) {
  try { await GOOGLE.accessToken(name); }
  catch (e) { console.error(`${name} token refresh failed:`, e.message); }
  let result;
  try { result = await GOOGLE.verify(name); }
  catch (e) { console.error(`${name} verification failed:`, e.message); result = { status: 'error', lastVerifiedAt: null }; }
  const meta = await GOOGLE.secureTokenStore.metadata(name).catch(() => null);
  const lastVerifiedAt = result.lastVerifiedAt || (meta && meta.lastVerifiedAt) || null;
  return { status: result.status, lastVerifiedAt, message: VERIFY_MESSAGES[result.status] || VERIFY_MESSAGES.error };
}
const keysUnavailable = (e) => { console.error('Activation keys unavailable:', e.message); return Object.assign(new Error('Activation keys are unavailable for a moment. Try again shortly.'), { status: 503 }); };
async function createActivationKey() {
  // Refuse rather than overwrite keys we could not read; the Redis error itself is logged, never sent to the caller.
  if (!activationKeysLoaded) await loadActivationKeys().catch((e) => { throw keysUnavailable(e); });
  const key = `JARVIS-${crypto.randomBytes(18).toString('base64url').toUpperCase()}`;
  const h = sha256(key);
  activationKeyHashes.add(h);
  // Strict write: a key that was not really saved must not be handed out (it would vanish on restart).
  try { await TOKEN_STORE.setStrict(ACTIVATION_KEY, JSON.stringify([...activationKeyHashes])); }
  catch (e) { activationKeyHashes.delete(h); throw Object.assign(new Error('Activation keys could not be saved. Try again shortly.'), { status: 503 }); }
  return key;
}
/** Uses up a one-time activation key. True if it was valid; it can never be used again. */
async function redeemActivationKey(key) {
  if (!activationKeysLoaded) await loadActivationKeys().catch((e) => { throw keysUnavailable(e); });
  const h = sha256(String(key || '').trim().toUpperCase());
  if (!activationKeyHashes.has(h)) return false;
  activationKeyHashes.delete(h);
  // Strict write: if the deletion can't be saved, the key would work again after a restart, so refuse instead.
  try { await TOKEN_STORE.setStrict(ACTIVATION_KEY, JSON.stringify([...activationKeyHashes])); }
  catch (e) { activationKeyHashes.add(h); throw Object.assign(new Error('Activation is unavailable for a moment. Try again shortly.'), { status: 503 }); }
  return true;
}

/** The CORS origin to send back for this request, or null (not an allowed site, or not a browser call). */
function corsOrigin(req) {
  const origin = req && req.headers && req.headers.origin;
  if (!origin) return null;
  if (ALLOWED_ORIGINS.includes('*')) return '*';
  return ALLOWED_ORIGINS.includes(origin.replace(/\/+$/, '')) ? origin : null;
}
function json(res, status, body) {
  const headers = {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff',
    Vary: 'Origin'
  };
  const origin = corsOrigin(res.req);
  if (origin) {
    headers['Access-Control-Allow-Origin'] = origin;
    headers['Access-Control-Allow-Headers'] = 'Content-Type, Authorization, X-Jarvis-Key, X-Jarvis-Session, X-Kalki-User-Id';
    headers['Access-Control-Allow-Methods'] = 'GET, POST, PATCH, OPTIONS';
  }
  res.writeHead(status, headers);
  res.end(JSON.stringify(body));
}
// Constant-time comparison (hashes have equal length), so response timing can't reveal the token.
const tokenDigest=(v)=>crypto.createHash('sha256').update(String(v)).digest();
// Wrong server tokens, personal keys and activation keys are counted per address (backend/auth-guard.js).
const AUTH_GUARD = createAuthGuard();
// A short server token could be guessed; it is refused (logged at start) until a longer one is set.
const MIN_TOKEN_LENGTH = 24;
if (API_TOKEN && API_TOKEN.length < MIN_TOKEN_LENGTH) console.error(`JARVIS_API_TOKEN is shorter than ${MIN_TOKEN_LENGTH} characters, so it is not accepted. Set a longer random token.`);
const tokenOk = (req) => API_TOKEN.length >= MIN_TOKEN_LENGTH && crypto.timingSafeEqual(tokenDigest(req.headers.authorization||''),tokenDigest(`Bearer ${API_TOKEN}`));
// A wrong secret counts once per distinct value (auth-guard), so one stale key saved in an app can't lock anyone out.
function authorized(req) {
  const ok = tokenOk(req);
  if (!ok && req.headers.authorization) AUTH_GUARD.fail(req, req.headers.authorization);
  return ok;
}
/** The owner: the server token, or the personal key the web app keeps on the owner's phone (X-Jarvis-Key). */
function isOwner(req) {
  if (tokenOk(req)) return true;
  const key = req.headers['x-jarvis-key'];
  if (PERSONAL.keyOk(key)) return true;
  if (key) AUTH_GUARD.fail(req, key);
  else if (req.headers.authorization) AUTH_GUARD.fail(req, req.headers.authorization);
  return false;
}
/** True when the request carries the valid server token or personal key. Counts nothing. */
const OWNER_ONLY_MESSAGE = 'Your Gmail, Calendar and Drive are private. Add your personal key: open the menu → Connectors → Personal key. Nothing was shown.';
// Client mistakes carry their HTTP status (400/413) so they are not reported as server errors (500).
const clientError=(message,status)=>Object.assign(new Error(message),{status});
// Every route expects a JSON object; null, arrays, numbers and strings are refused with 400.
// A too-large body is drained and dropped (not kept), so the 413 answer still reaches the caller.
// setEncoding: a Telugu or Hindi letter split across two network packets stays whole (joining raw pieces broke it).
function readBody(req) { return new Promise((resolve,reject)=>{ let data='', tooBig=false; req.setEncoding('utf8'); req.on('data',c=>{if(tooBig)return;data+=c;if(data.length>262144){tooBig=true;data='';reject(clientError('Request body too large',413));}}); req.on('end',()=>{if(tooBig)return;let value;try{value=data?JSON.parse(data):{};}catch{return reject(clientError('Invalid JSON',400));} if(!value||typeof value!=='object'||Array.isArray(value)) return reject(clientError('Send a JSON object',400)); resolve(value);}); req.on('error',reject); }); }
// Admin dashboard, beta access, billing status and WhatsApp policy routes (backend/admin-routes.js).
const ADMIN = createAdminRoutes({
  authorized, isOwner, json, readBody,
  statusRows: async (flags) => ({Backend:true,'WhatsApp bridge':Boolean(WPP_BRIDGE_URL&&WPP_BRIDGE_TOKEN),'AI automation':Boolean(process.env.GEMINI_API_KEY||process.env.GOOGLE_AI_API_KEY),'Explicit-action guard':true,'Keep-alive (24/7)':Boolean(keepAlive.state.enabled),Telegram:PERSONAL.configured.telegram()&&Boolean(process.env.TELEGRAM_CHAT_ID),'Daily digest':flags.dailyDigest}),
  onFlagsChanged: (flags) => applyKeepAlive(flags)
});
function detectSkill(text='') {
  const patterns = {youtubeAnalytics:/youtube\s+(?:channel\s+)?(?:analytics|stats|statistics|report)/i,dailyAiLaunchUpdate:/\b(?:daily|today(?:'s)?|new|latest)\s+AI\s+(?:launch(?:es)?|release(?:s)?|tools?|models?)\b|AI\s+launch\s+updates?/i,whatsappAudioTranscription:/whatsapp.*\b(?:audio|voice|transcri(?:be|ption)|summar(?:ize|y))\b|\b(?:audio|voice)\b.*whatsapp/i,unavailableTimeReplyDrafts:/\b(?:unavailable|busy|out of office|ooo|can't take calls?)\b.*\b(?:reply|response|draft)|\b(?:reply|response|draft)\b.*\b(?:unavailable|busy|out of office|ooo)\b/i,dayOrganizer:/\b(?:organize|plan)\b.*\b(?:day|today|calendar|tasks?|email)|\b(?:day|today)\b.*\b(?:organize|plan)\b/i,stayInTouch:/\b(?:stay in touch|keep in touch|follow[- ]?ups?|check in)\b.*\b(?:contacts?|people|conversation|messages?|email)|\b(?:contacts?|people)\b.*\b(?:follow[- ]?ups?|stay in touch)\b/i,whatsapp:/whatsapp|message|reply|chat/i,search:/google|search|web|news|weather/i,youtube:/youtube|video/i,email:/email|mail|gmail|outlook/i,calendar:/calendar|schedule|meeting|event/i,tasks:/task|reminder|todo/i,contacts:/contact|phone number|address book/i,drive:/drive|file|folder|upload|download/i,documents:/pdf|word|docx|excel|xlsx|spreadsheet|powerpoint|pptx/i,travel:/flight|hotel|travel|trip/i,places:/restaurant|place|shop|near me|directions/i,prices:/price|cost|cheap|compare|buy/i,media:/image|photo|picture|video edit/i,automation:/automate|automation|workflow|multi[- ]step/i,memory:/remember|memory|save this/i};
  return Object.keys(patterns).find(key=>patterns[key].test(text)) || null;
}
function isExplicitAction(text='') { return /\b(open|launch|start|send|reply|message|tell|search|find|create|add|schedule|show|check|compare|read|save|remember|plan|organize|draft|transcribe|summarize|summarise|follow[- ]?up|check in)\b|\b(?:daily|today(?:'s)?|new|latest)\s+AI\s+(?:launch(?:es)?|release(?:s)?|tools?|models?)\b|AI\s+launch\s+updates?|chey|pampu|cheppu|choodu|vetuku|teruvu/i.test(text); }
async function whatsappRequest(path,payload) {
  if (!WPP_BRIDGE_URL || !WPP_BRIDGE_TOKEN) return {configured:false, executed:false, message:'WhatsApp is not connected. No message was sent.'};
  const r=await fetch(`${WPP_BRIDGE_URL.replace(/\/$/,'')}${path}`,{method:'POST',headers:{'Content-Type':'application/json','Authorization':`Bearer ${WPP_BRIDGE_TOKEN}`},body:JSON.stringify(payload)});
  const body=await r.json().catch(()=>({})); if(!r.ok) throw new Error(body.message||'WhatsApp bridge request failed'); return {...body,executed:true};
}
// Gulf currencies that Frankfurter (ECB rates) doesn't list are fixed to the US dollar, so they convert through USD.
const USD_PEGS = { AED: 3.6725, SAR: 3.75, QAR: 3.64, OMR: 0.3845, BHD: 0.376 };
/** { value, date, pegged: [codes] } or { unsupported: code } for a currency with no reference rate. */
async function convertCurrency(amount, from, to) {
  const pegged = [from, to].filter((c) => USD_PEGS[c]);
  const base = USD_PEGS[from] ? 'USD' : from, target = USD_PEGS[to] ? 'USD' : to;
  const baseAmount = USD_PEGS[from] ? amount / USD_PEGS[from] : amount, factor = USD_PEGS[to] || 1;
  if (base === target) return { value: baseAmount * factor, date: null, pegged };
  const r = await fetch(`https://api.frankfurter.app/latest?amount=${baseAmount}&from=${base}&to=${target}`);
  if (r.status === 404 || r.status === 422) return { unsupported: [from, to].filter((c) => !USD_PEGS[c]).join(' or ') };
  if (!r.ok) throw new Error('provider unavailable');
  const d = await r.json(); const value = d?.rates?.[target];
  if (typeof value !== 'number') throw new Error('value unavailable');
  return { value: value * factor, date: d.date || null, pegged };
}
// Dictionary, Wikipedia and currency answers are reused for a short time (backend/safe-cache.js); weather, Bitcoin and news never are.
const LIVE_CACHE = createSafeCache();
function liveTool(tool, text, context) { return LIVE_CACHE.wrap(tool, text, () => fetchLiveTool(tool, text, context)); }
async function fetchLiveTool(tool, text, context = {}) {
  try {
    if (tool === 'bitcoin') { const r=await fetch('https://api.coingecko.com/api/v3/simple/price?ids=bitcoin&vs_currencies=inr'); if(!r.ok) throw new Error('provider unavailable'); const d=await r.json(); const v=d?.bitcoin?.inr; if(typeof v!=='number') throw new Error('value unavailable'); return {executed:true,tool,message:`Bitcoin price: ₹${v.toLocaleString('en-IN')} (live provider result).`,source:'CoinGecko'}; }
    if (tool === 'currency') {
      const pair=parseCurrency(text); if(!pair) return {executed:false,tool,needsAI:true,message:'Please say an amount and two currencies, for example: convert 100 USD to INR.'};
      const {amount,from,to}=pair; const shown=(n)=>n.toLocaleString('en-IN',{maximumFractionDigits:n<1?6:2});
      if(from===to) return {executed:true,tool,message:`${shown(amount)} ${from} = ${shown(amount)} ${to}.`};
      const r=await convertCurrency(amount,from,to);
      if(r.unsupported) return {executed:false,tool,needsAI:true,message:`I don’t have a reference rate for ${r.unsupported}. No value was invented.`};
      return {executed:true,tool,message:`${shown(amount)} ${from} = ${shown(r.value)} ${to} (Frankfurter reference rate${r.date?` for ${r.date}`:''}${r.pegged.length?`; ${r.pegged.join(' and ')} at its fixed US dollar rate`:''}).`,source:'Frankfurter'};
    }
    if (tool === 'wikipedia') return await wikipediaAnswer(text);
    if (tool === 'weather') return await weatherAnswer(text, context);
    if (tool === 'techNews') {
      // Hacker News public API: free, no API key.
      const r=await fetch('https://hacker-news.firebaseio.com/v0/topstories.json'); if(!r.ok) throw new Error('provider unavailable');
      const ids=((await r.json())||[]).slice(0,5);
      const items=(await Promise.all(ids.map(id=>fetch(`https://hacker-news.firebaseio.com/v0/item/${id}.json`).then(x=>x.ok?x.json():null).catch(()=>null)))).filter(x=>x&&x.title);
      if(!items.length) throw new Error('value unavailable');
      return {executed:true,tool,source:'Hacker News',message:'Top tech news now:\n'+items.map((x,i)=>`${i+1}. ${x.title}`).join('\n')};
    }
    if (tool === 'meaning') {
      const word=extractAfter(text,[/(?:meaning of|define|definition of)\s+([A-Za-z-]+)/i,/what does\s+([A-Za-z-]+)\s+mean/i,/([A-Za-z-]+)\s+meaning/i]);
      if(!word) return {executed:false,tool,message:'Tell me the word. For example: meaning of happy.'};
      const r=await fetch(`https://api.dictionaryapi.dev/api/v2/entries/en/${encodeURIComponent(word.toLowerCase())}`);
      if(r.status===404) return {executed:false,tool,message:`I could not find the word “${word}” in the dictionary.`};
      if(!r.ok) throw new Error('provider unavailable');
      const m=(await r.json())?.[0]?.meanings?.[0]; const def=m?.definitions?.[0]?.definition; if(!def) throw new Error('value unavailable');
      return {executed:true,tool,speak:true,source:'Free Dictionary',message:`${word} (${m.partOfSpeech}): ${def}`};
    }
  } catch (_) { return {executed:false,tool,unavailable:true,message:`${TOOL_REGISTRY[tool].name} is temporarily unavailable. No value was invented.`}; }
  return {executed:false,tool,unavailable:true,message:`${TOOL_REGISTRY[tool].name} is unavailable.`};
}
// Read-only asks ("show meetings for tomorrow", "check email") can be answered from the owner's Google account.
const GOOGLE_SKILLS = { email: 'gmail', calendar: 'calendar', drive: 'drive' };
const wantsToRead = (text) => /\b(show|check|read|list|see|view|open|get|any|what|search|find)\b/i.test(text) && !/\b(create|add|schedule|book|send|reply|draft|write|delete|cancel|move|upload)\b/i.test(text);
// Places, travel and shopping open a results page, like search, when the ask is a lookup ("find restaurants near me").
const wantsLookup = (text) => /^\s*(?:please\s+)?(?:find|search|show|look\s+(?:up|for)|open|get|check|compare|book)\b/i.test(text) || /\bnear\s+me\b|\bdirections\s+to\b/i.test(text);
function resultsPage(skill, text) {
  const q = text.replace(/^\s*(?:please\s+)?(?:find|search(?:\s+for)?|show|look\s+(?:up|for)|open|get|check|compare|book)\s+(?:me\s+)?(?:the\s+)?/i, '').replace(/\s+on\s+google(?:\s+maps)?$/i, '').replace(/[?.!]+$/, '').trim();
  if (!q) return null;
  const e = encodeURIComponent(q);
  if (skill === 'places') return { url: `https://www.google.com/maps/search/?api=1&query=${e}`, where: 'Google Maps', q };
  if (skill === 'prices') return { url: `https://www.google.com/search?tbm=shop&q=${e}`, where: 'Google Shopping', q };
  if (/\bflights?\b/i.test(q)) return { url: `https://www.google.com/travel/flights?q=${e}`, where: 'Google Flights', q };
  if (/\b(?:hotels?|stays?|resorts?)\b/i.test(q)) return { url: `https://www.google.com/travel/search?q=${e}`, where: 'Google Hotels', q };
  return { url: `https://www.google.com/search?q=${e}`, where: 'Google', q };
}
/** Day Organizer: a real plan from the owner's Google Calendar and Gmail when connected; otherwise what's needed. */
// "Latest AI launches" fetches four sites: share one answer for 10 minutes and one fetch at a time.
let aiLaunchCache=null, aiLaunchInFlight=null;
async function cachedAiLaunchUpdate(now=Date.now()) {
  if(aiLaunchCache&&now-aiLaunchCache.at<10*60*1000) return aiLaunchCache.report;
  if(!aiLaunchInFlight) aiLaunchInFlight=buildDailyAiLaunchUpdate().then((report)=>{aiLaunchCache={at:Date.now(),report};return report;}).finally(()=>{aiLaunchInFlight=null;});
  return aiLaunchInFlight;
}
async function dayOrganizer(isOwnerFn) {
  if (isOwnerFn()) { const plan = await GOOGLE_DATA.dayPlan(); if (plan) return plan; }
  return handleSkill('dayOrganizer');
}
// Typed or spoken commands are short. Longer text is cut to this many characters before any pattern runs on it:
// some skill patterns slow down a lot on very long text (seconds at 250 KB), which anyone could use to stall the server.
// A command is cut rather than refused, so the person still gets an answer, with a note that only the start was read.
const MAX_COMMAND_CHARS = 1000;
const TRUNCATED_NOTE = `Only the first ${MAX_COMMAND_CHARS} characters of your message were read.`;
/** Cuts text to max characters without leaving half of an emoji (a lone surrogate) at the end. */
const cutText = (text, max) => text.slice(0, max).replace(/[\uD800-\uDBFF]$/, '');
async function routeCommand(body, options) {
  const raw = String(body.text || '').trim(); // spaces at the ends are dropped anyway: they never make a command "too long"
  if (raw.length <= MAX_COMMAND_CHARS) return routeCommandText(body, options);
  const result = await routeCommandText({ ...body, text: cutText(raw, MAX_COMMAND_CHARS) }, options);
  if (!result || typeof result !== 'object') return result;
  return { ...result, truncated: true, note: TRUNCATED_NOTE, ...(typeof result.message === 'string' ? { message: `${result.message} (${TRUNCATED_NOTE})` } : {}) };
}
async function routeCommandText(body, { personalKey = '', isOwner: ownerFn = () => false } = {}) {
  let ownerAnswer;
  const owner = () => (ownerAnswer === undefined ? (ownerAnswer = Boolean(ownerFn())) : ownerAnswer);
  const text=String(body.text||'').trim();
  // Telegram and Notion first, so words like "time" inside a note don't trigger other tools. A wrong key is counted.
  if (body.confirmId || PERSONAL.detect(text)) owner();
  const personal=await PERSONAL.handle(body,personalKey); if(personal) return personal;
  if(!text) throw clientError('Command text is required',400);
  const everydayTool=detectEverydayTool(text);
  if (everydayTool) {
    if (!everydayExplicit(text,everydayTool)) return {executed:false,explicitOnly:true,tool:everydayTool,message:`${TOOL_REGISTRY[everydayTool].name} is ready. Please explicitly ask me to use it.`};
    // The page's own time zone, language and (optional) city or coordinates; each tool checks them before use.
    const context={timeZone:body.timeZone,language:body.language,city:body.city,latitude:body.latitude,longitude:body.longitude};
    if (TOOL_REGISTRY[everydayTool].kind === 'local') return runLocalTool(everydayTool,text,context);
    return liveTool(everydayTool,text,context);
  }
  const googleIntent=GOOGLE_DATA.detectGoogleIntent(text);
  if(googleIntent) {
    // Email senders, events and file names are private: only the owner may read them.
    if(!owner()) return {executed:false,needsPersonalKey:true,intent:googleIntent,message:OWNER_ONLY_MESSAGE};
    return GOOGLE_DATA.answerGoogle(googleIntent,text);
  }
  const skill=detectSkill(text);
  if(!skill || (skill!=='youtubeAnalytics' && !isExplicitAction(text))) return {executed:false,explicitOnly:true,reason:'Ask with an explicit action (for example: search, create, send, or show).'};
  if(skill==='youtubeAnalytics') {
    const report=await cachedDailyYouTubeAnalytics();
    return { executed: report.ok===true, skill, action: 'report', report, speak: true, message: summarizeYouTube(report) };
  }
  if(skill==='dailyAiLaunchUpdate') {
    const report=await cachedAiLaunchUpdate();
    const items=report.items||[];
    const message=items.length?`AI launches from the last 24 hours:\n${items.slice(0,6).map((x,i)=>`${i+1}. ${x.source}: ${x.title}`).join('\n')}`:'No new AI launch posts from OpenAI, Google AI, Anthropic or Hugging Face in the last 24 hours.';
    return { executed: true, skill, action: 'report', report, speak: true, sent: false, scheduled: false, message };
  }
  if(skill==='dayOrganizer') return dayOrganizer(owner);
  if(SKILL_HANDLERS[skill]) return handleSkill(skill);
  if(GOOGLE_SKILLS[skill] && wantsToRead(text) && owner() && await GOOGLE_DATA.isConnected(GOOGLE_SKILLS[skill])) return GOOGLE_DATA.answerGoogle(GOOGLE_SKILLS[skill],text);
  // "search flights to goa", "search restaurants near me": the travel or maps page is more useful than plain results.
  const lookupSkill=skill==='search'&&wantsLookup(text)?(/\b(?:flights?|hotels?)\b/i.test(text)?'travel':/\bnear\s+me\b|\brestaurants?\b/i.test(text)?'places':null):null;
  if(lookupSkill) { const page=resultsPage(lookupSkill,text); if(page) return {executed:true,skill:lookupSkill,url:page.url,openOnly:true,message:`Opening ${page.where} for “${page.q}”. Nothing was booked or bought.`}; }
  if(skill==='search'||skill==='youtube') {
    // No paid search API is set up, so open the results page instead.
    const q=extractAfter(text,[/\b(?:search|google|find|look up)\b\s+(?:the\s+)?(?:web|internet|google|youtube)?\s*(?:for|about)?\s*(.+)/i,/\b(?:show|play|open)\b\s+(?:me\s+)?(.+?)(?:\s+on\s+youtube)?$/i]).replace(/\s+on\s+(?:google|youtube)$/i,'').replace(/^(?:the\s+)?(?:web|internet|google|youtube|videos?)$/i,'');
    if(!q) return {executed:false,skill,message:'Tell me what to search for. For example: search the web for best phones 2026.'};
    const yt=skill==='youtube';
    return {executed:true,skill,url:yt?`https://www.youtube.com/results?search_query=${encodeURIComponent(q)}`:`https://www.google.com/search?q=${encodeURIComponent(q)}`,message:`Opening ${yt?'YouTube':'Google'} results for “${q}”.`};
  }
  if(['places','travel','prices'].includes(skill) && wantsLookup(text) && (skill!=='prices'||/\b(?:prices?|cheap\w*|buy|deals?|costs?)\b/i.test(text))) {
    const page=resultsPage(skill,text);
    if(page) return {executed:true,skill,url:page.url,openOnly:true,message:`Opening ${page.where} for “${page.q}”. Nothing was booked or bought.`};
  }
  if(skill==='whatsapp') {
    if(/\b(open|launch|start)\b.*whatsapp|whatsapp.*\b(open|launch|start)\b/i.test(text)) return {executed:true,skill,action:'open',url:'https://wa.me/',message:'Opening WhatsApp. No message was sent.'};
    return {executed:false,skill,action:'send_or_reply',requires:['recipient','message'],providerConnected:Boolean(WPP_BRIDGE_URL&&WPP_BRIDGE_TOKEN),message:'WhatsApp command received, but no message was sent without a connected bridge and complete recipient/message.'};
  }
  return {executed:false,skill,providerConnected:false,skillInfo:SKILLS[skill],message:`${SKILLS[skill].name} is recognized, but its provider is not connected. Nothing was executed.`};
}
// At most RATE_LIMIT_PER_MINUTE (default 60, backend/rate-limiter.js) requests a minute per address on each of these route groups.
const RATE_LIMIT=createRateLimiter({limit:limitFromEnv()});
// Beta requests are saved for the admin to approve, so an address may make only a few an hour: one person can't fill the list.
const BETA_LIMIT=createRateLimiter({limit:5,windowMs:60*60*1000});
const inWords=(seconds)=>seconds>120?`${Math.ceil(seconds/60)} minutes`:`${seconds} seconds`;
function rateLimitGroup(pathname,method) {
  if(pathname==='/api/beta/access'&&method==='POST') return 'beta';
  if(pathname==='/api/command') return 'command';
  if(pathname.startsWith('/api/interaction/')) return 'interaction';
  if(pathname==='/api/intelligence/plan') return 'plan';
  if(pathname==='/api/youtube/analytics') return 'youtube';
  return null;
}
// Analysis and plan previews refuse long text (400) instead of cutting it: their answer is about the whole text, so a
// result for only part of it would be wrong without saying so. The app's own fields stay well under the limit.
const tooLong=(value)=>value!=null&&String(value).length>MAX_COMMAND_CHARS;
const TOO_LONG={ok:false,message:`Message too long. Keep it under ${MAX_COMMAND_CHARS} characters.`};
async function handleRequest(req,res) {
  if(req.method==='OPTIONS') return json(res,204,{});
  const url=new URL(req.url,`http://${req.headers.host}`);
  const presentsSecret=Boolean(req.headers.authorization||req.headers['x-jarvis-key'])||url.pathname==='/api/access/activate';
  // While an address is blocked the right key is refused too, so the answer can't tell a guesser which key was right.
  if(presentsSecret&&AUTH_GUARD.blocked(req)) return json(res,429,{ok:false,message:'Too many wrong keys from this address. Try again in 15 minutes.'});
  const limitGroup=rateLimitGroup(url.pathname,req.method);
  if(limitGroup) {
    const verdict=(limitGroup==='beta'?BETA_LIMIT:RATE_LIMIT).take(req,limitGroup);
    if(!verdict.allowed) { res.setHeader('Retry-After',String(verdict.retryAfterSeconds)); return json(res,429,{ok:false,rateLimited:true,retryAfterSeconds:verdict.retryAfterSeconds,message:`Too many requests from this address. Try again in ${inWords(verdict.retryAfterSeconds)}.`}); }
  }
  try {
    if(req.method==='GET'&&url.pathname==='/api/health') return json(res,200,{ok:true,service:'jarvis-backend',version:VERSION,...RELIABILITY.uptime(),keepAlive:keepAliveStatus(),explicitActionsOnly:true,backgroundReplies:false,whatsappBridge:Boolean(WPP_BRIDGE_URL&&WPP_BRIDGE_TOKEN),googleOAuth:googleConfigured(),skills:Object.keys(SKILLS),everydayTools:Object.keys(TOOL_REGISTRY)});
    if(req.method==='GET'&&url.pathname==='/api/interaction/brain') return json(res,200,{ok:true,capabilities:['acknowledgement','follow_up','clarification','emotion_tone','recent_context','opt_in_greeting_preview'],policy:INTERACTION.DEFAULT_POLICY,note:'No background messages or actions are performed.'});
    if(req.method==='POST'&&url.pathname==='/api/interaction/analyze') { const body=await readBody(req); if(tooLong(body.text)) return json(res,400,TOO_LONG); return json(res,200,INTERACTION.analyze(body)); }
    if(req.method==='POST'&&url.pathname==='/api/interaction/greeting-preview') { const body=await readBody(req); if(tooLong(body.profile&&body.profile.displayName)) return json(res,400,TOO_LONG); return json(res,200,{ok:true,preview:INTERACTION.morningGreetingPreview(body)}); }
    if(req.method==='GET'&&url.pathname==='/api/tools') return json(res,200,{ok:true,tools:TOOL_REGISTRY,note:'All tools are explicit-command-only. Live values are returned only from verified provider responses; unavailable values are never guessed.'});
    if(req.method==='GET'&&url.pathname==='/api/connectors/status') return json(res,200,{ok:true,providers:await connectorStatus(),note:'Safe configuration booleans only; secrets and tokens are never returned.'});
    const verifyMatch=url.pathname.match(/^\/api\/connectors\/([A-Za-z]+)\/verify$/);
    if(req.method==='GET'&&verifyMatch) {
      const provider=verifyMatch[1], providers=await connectorStatus();
      if(!(provider in providers)) return json(res,404,{ok:false,message:'Unknown connector.'});
      if(GOOGLE.provider(provider)) {
        // The live check uses the owner's Google token, so only the owner may run it; others see the saved status.
        if(!isOwner(req)) { const s=providers[provider]; return json(res,200,{ok:true,provider,executed:false,...s,message:VERIFY_MESSAGES[s.status]||VERIFY_MESSAGES.error}); }
        const v=await verifyGoogle(provider); return json(res,200,{ok:true,provider,executed:false,...v});
      }
      if(NOT_BUILT[provider]) return json(res,200,{ok:true,provider,status:'not_connected',available:false,reason:'not_implemented',executed:false,message:NOT_BUILT[provider]});
      const ready=providers[provider];
      const hints={whatsapp:'WhatsApp is not connected. Sending messages needs a private WhatsApp bridge (WPP_BRIDGE_URL and WPP_BRIDGE_TOKEN on the server). You can still say "open WhatsApp".'};
      return json(res,200,{ok:true,provider,status:ready?'connected':'not_connected',executed:false,message:ready?'Setup found on the server. Nothing was executed.':(hints[provider]||'Not set up yet. The required server settings are missing. Nothing was executed.')});
    }
    // OAuth start/callback are public by design; signed, short-lived, single-use state
    // prevents token leakage. Tokens are never returned to the client.
    // Connecting a Google account is owner-only, or a stranger could swap in their own account. The web app POSTs
    // with the personal key and then opens the returned Google page; a plain link (GET) is refused.
    if(url.pathname==='/api/google/oauth/start'&&(req.method==='GET'||req.method==='POST')) {
      if(req.method==='GET') return json(res,405,{ok:false,message:'Open Connectors in the app and tap Connect securely (it needs your personal key).'});
      if(!isOwner(req)) return json(res,401,{ok:false,needsPersonalKey:true,message:'Connecting Google needs your personal key (menu → Connectors → Personal key).'});
      const body=await readBody(req);
      const name=String(body.provider||url.searchParams.get('provider')||'');
      if(!GOOGLE.provider(name)) return json(res,400,{ok:false,message:'Unsupported Google provider',providers:Object.keys(GOOGLE.PROVIDERS)});
      try { return json(res,200,{ok:true,url:GOOGLE.authorizationUrl(name)}); }
      catch(error) { return json(res,503,{ok:false,message:error.message}); }
    }
    if(req.method==='GET'&&url.pathname==='/api/google/oauth/callback') {
      const state=GOOGLE.consumeState(url.searchParams.get('state'));
      if(!state) return json(res,400,{ok:false,message:'Invalid or expired Google OAuth state'});
      if(url.searchParams.get('error')) return json(res,400,{ok:false,message:'Google authorization was not completed'});
      const code=url.searchParams.get('code'); if(!code) return json(res,400,{ok:false,message:'Google authorization code is missing'});
      try { await GOOGLE.secureTokenStore.set(state.provider,await GOOGLE.exchangeCode(code)); res.writeHead(200,{'Content-Type':'text/html; charset=utf-8','Cache-Control':'no-store'}); return res.end(`<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1"><title>Connected</title><body style="font:16px system-ui;padding:24px;background:#0b0d12;color:#f1f3f7"><h2>✅ ${state.provider==='gmail'?'Gmail':state.provider==='calendar'?'Google Calendar':'Google Drive'} connected</h2><p>Go back to KALKI and ask, for example: <b>${state.provider==='gmail'?'show my emails':state.provider==='calendar'?'what is on my calendar today':'show my drive files'}</b>.</p></body>`); }
      // The reason is logged, never sent: it could name server settings. No token or code is ever in the answer.
      catch(error) { console.error('Google sign-in could not be completed:',error.message); return json(res,503,{ok:false,message:'Google sign-in could not be completed. Open Connectors in the app and tap Connect securely again.'}); }
    }
    // Daily digests for the owner's own chats. Server token only (the daily GitHub workflow sends it).
    const digestRoutes={'/api/automation/morning-digest':DIGEST.SECTIONS,'/api/automation/daily-ai-launch':['ai']};
    if(req.method==='POST'&&digestRoutes[url.pathname]) {
      if(!authorized(req)) return json(res,401,{ok:false,message:'Automation requires the server token.'});
      await ADMIN.ready;
      if(!ADMIN.flags().dailyDigest) return json(res,409,{ok:false,sent:false,message:'The daily digest is turned off in the Admin dashboard (feature flag dailyDigest).'});
      const body=await readBody(req);
      const city=typeof body.city==='string'&&/^[\p{L} .'-]{2,60}$/u.test(body.city.trim())?body.city.trim():undefined;
      const digest=await DIGEST.buildMorningDigest({sections:digestRoutes[url.pathname],city});
      if(body.dryRun===true) return json(res,200,{ok:true,sent:false,dryRun:true,digest});
      const delivered=await DIGEST.deliver(digest.text,{telegram:TELEGRAM,whatsappSend:(recipient,message)=>whatsappRequest('/send',{recipient,message,source:'jarvis-morning-digest'})});
      if(!delivered.length) return json(res,503,{ok:false,sent:false,digest,message:'No delivery channel is set up. Set TELEGRAM_BOT_TOKEN and TELEGRAM_CHAT_ID (or the WhatsApp bridge with WPP_SELF_CHAT_ID) on the server.'});
      const sent=delivered.some(d=>d.sent);
      ADMIN.audit('automation.digest',{route:url.pathname,sent,channels:delivered.map(d=>`${d.channel}:${d.sent?'sent':'failed'}`).join(', ')});
      return json(res,sent?200:502,{ok:sent,sent,delivered,digest,message:sent?'Digest sent to your own chat.':'Every delivery channel failed. Nothing was sent.'});
    }
    if(req.method==='POST'&&url.pathname==='/api/admin/activation-keys') {
      if(!authorized(req)) return json(res,401,{ok:false,message:'Admin access requires the server token.'});
      let key; try { key=await createActivationKey(); } catch(e) { return json(res,e.status||503,{ok:false,message:e.message}); }
      return json(res,201,{ok:true,key,storage:process.env.REDIS_URL?'sha256 hash in Redis':'sha256 hash in process memory (set REDIS_URL to keep keys across restarts)',oneTime:true});
    }
    if(req.method==='POST'&&url.pathname==='/api/access/activate') {
      // A one-time key from the Admin dashboard approves this beta user and is then deleted.
      const body=await readBody(req); const email=String(body.email||'').trim().toLowerCase();
      if(!/^[^@\s]{1,64}@[^@\s]{1,190}$/.test(email)||typeof body.key!=='string') return json(res,400,{ok:false,message:'Send your email and the activation key.'});
      await ACCESS.ready;
      if(!ACCESS.isLoaded()) return json(res,503,{ok:false,message:'Activation is unavailable for a moment. Try again shortly.'});
      const current=ACCESS.listUsers().find(u=>u.id===email);
      if(current&&['revoked','suspended'].includes(current.betaStatus)) return json(res,403,{ok:false,message:'This account was suspended by the admin. An activation key cannot turn it back on.'});
      let valid;
      try { valid=await redeemActivationKey(body.key); } catch(e) { return json(res,e.status||503,{ok:false,message:e.message}); }
      if(!valid) { AUTH_GUARD.fail(req); return json(res,403,{ok:false,message:'That activation key is not valid or was already used.'}); }
      const entitlement=ACCESS.setBetaStatus(email,'approved');
      ADMIN.audit('beta.activated_with_key',{user:email});
      return json(res,200,{ok:true,entitlement,message:'Activated. The key has been used up.'});
    }
    if(await ADMIN.handle(req,res,url)) return;
    if((req.method==='GET'&&url.pathname==='/api/google/status')||(req.method==='POST'&&url.pathname==='/api/google/disconnect')) {
      if(!isOwner(req)) return json(res,401,{ok:false,needsPersonalKey:true,message:'Google provider management needs your personal key or the server token.'});
      if(req.method==='POST') { const body=await readBody(req); if(!GOOGLE.provider(body.provider)) return json(res,400,{ok:false,message:'Unsupported Google provider'}); await GOOGLE.secureTokenStore.delete(body.provider); return json(res,200,{ok:true,provider:body.provider,disconnected:true}); }
      const providers={}; for(const name of Object.keys(GOOGLE.PROVIDERS)) { try { providers[name]=Boolean(await GOOGLE.secureTokenStore.get(name)); } catch { providers[name]=false; } }
      return json(res,200,{ok:true,providers,note:'Connected status only; no access tokens are returned.'});
    }
    if(req.method==='GET'&&url.pathname==='/api/skills') return json(res,200,{ok:true,skills:Object.fromEntries(Object.entries(SKILLS).map(([id,meta])=>[id,{id,...meta,handler:Boolean(SKILL_HANDLERS[id])}]))});
    if(req.method==='GET'&&url.pathname==='/api/intelligence/status') return json(res,200,{ok:true,capabilities:ADVANCED.capabilityStatus(),policy:'explicit consent and approval gates; no autonomous execution'});
    if(req.method==='POST'&&url.pathname==='/api/intelligence/plan') { const body=await readBody(req); if(tooLong(body.text)) return json(res,400,TOO_LONG); return json(res,200,{ok:true,plan:ADVANCED.preparePlan(body.text)}); }
    // Ownership is checked only when the command needs it (Google data, Telegram/Notion, Day Organizer).
    if(req.method==='POST'&&url.pathname==='/api/command') return json(res,200,{ok:true,result:await routeCommand(await readBody(req),{personalKey:req.headers['x-jarvis-key'],isOwner:()=>isOwner(req)})});
    const directSkillRoutes = {'/api/skills/day-organizer':'dayOrganizer','/api/skills/stay-in-touch':'stayInTouch','/api/skills/whatsapp-audio':'whatsappAudioTranscription','/api/skills/unavailable-time-reply-drafts':'unavailableTimeReplyDrafts'};
    if(req.method==='POST'&&directSkillRoutes[url.pathname]) {
      const skill=directSkillRoutes[url.pathname]; const body=await readBody(req);
      // Same 1000-character rule as /api/command's other free-text routes; the text is refused, never cut and acted on.
      if(tooLong(body.text)||tooLong(body.command)) return json(res,400,TOO_LONG);
      const text=String(body.text||body.command||'').trim();
      if(!text || !isExplicitAction(text)) return json(res,200,{ok:true,result:{executed:false,skill,explicitOnly:true,reason:'An explicit action is required. Nothing was executed.'}});
      return json(res,200,{ok:true,result:skill==='dayOrganizer'?await dayOrganizer(()=>isOwner(req)):handleSkill(skill)});
    }
    if(req.method==='POST'&&url.pathname==='/api/youtube/analytics') { const report=await cachedDailyYouTubeAnalytics(); return json(res,200,{...report,summary:summarizeYouTube(report)}); }
    if(req.method==='POST'&&url.pathname==='/api/whatsapp/send') {
      if(!authorized(req)) return json(res,401,{ok:false,message:'Provider execution requires the server token.'});
      const body=await readBody(req);
      // Plain text only: a recipient (name, number or chat id) up to 100 characters and a message up to 4096 characters.
      const recipient=typeof body.recipient==='string'?body.recipient.trim():'', text=typeof body.message==='string'?body.message.trim():'';
      if(!recipient||!text) return json(res,400,{ok:false,message:'recipient and message are required'});
      if(recipient.length>100||text.length>4096) return json(res,400,{ok:false,message:'recipient must be at most 100 characters and message at most 4096.'});
      return json(res,200,{ok:true,result:await whatsappRequest('/send',{recipient,message:text,source:'jarvis-explicit-command'})});
    }
    return json(res,404,{ok:false,message:'Not found'});
  } catch(error) {
    // Client mistakes keep their status and message; anything unexpected is logged and answered without internals.
    if(error.status) return json(res,error.status,{ok:false,message:error.message});
    console.error('Request failed:',req.method,url.pathname,error);
    return json(res,500,{ok:false,message:'Something went wrong on the server. Nothing was changed.'});
  }
}
// Catch every error (for example invalid JSON) so one bad request cannot crash the server.
const server=http.createServer(async(req,res)=>{
  try { await handleRequest(req,res); }
  catch(error) { if(!res.headersSent) json(res,400,{ok:false,message:error.message||'Bad request'}); else res.end(); }
});
RELIABILITY.tuneServer(server);
let listening=false;
// The keepAlive feature flag (Admin dashboard) can switch the self-ping off and on without a redeploy.
function applyKeepAlive(flags) {
  if(!listening) return;
  if(flags.keepAlive&&!keepAlive.state.enabled) keepAlive=RELIABILITY.startKeepAlive();
  else if(!flags.keepAlive&&keepAlive.state.enabled) { keepAlive.stop(); keepAlive={state:{enabled:false}}; }
}
function keepAliveStatus() { const s=keepAlive.state; return {enabled:s.enabled,intervalMinutes:s.intervalMinutes,lastPingAt:s.lastPingAt||null,lastOk:s.lastOk??null}; }
server.listen(PORT,()=>{
  console.log(`JARVIS backend listening on ${PORT}`);
  listening=true;
  if(ADMIN.flags().keepAlive) keepAlive=RELIABILITY.startKeepAlive();
  console.log(keepAlive.state.enabled?`Keep-alive on: pinging own health every ${keepAlive.state.intervalMinutes} min so the free server never sleeps.`
    :ADMIN.flags().keepAlive?'Keep-alive off (no RENDER_EXTERNAL_URL or KEEP_ALIVE_URL).':'Keep-alive off (turned off in the Admin dashboard).');
});
RELIABILITY.installProcessGuards(server,{onStop:()=>{ if(keepAlive.stop) keepAlive.stop(); return ACCESS.flush(); }});
