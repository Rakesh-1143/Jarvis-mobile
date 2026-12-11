'use strict';
// Read-only Gmail, Calendar and Drive answers for explicit user commands.
const GOOGLE = require('./google-oauth');

// "show my emails", "what's on my calendar today", "my drive files", ...
const GOOGLE_INTENT = {
  gmail: /\b(?:my|unread|latest|recent|new)\s+(?:\w+\s+)?(?:e-?mails?|mails?|inbox|gmail)\b|\b(?:check|show|read|open)\s+(?:my\s+)?(?:gmail|inbox)\b/i,
  calendar: /\b(?:my|today'?s|tomorrow'?s)\s+(?:\w+\s+)?(?:calendar|events?|meetings?|schedule|agenda)\b|\bon my calendar\b/i,
  drive: /\b(?:my|recent)\s+(?:\w+\s+)?(?:google\s+)?drive(?:\s+files)?\b|\bmy\s+(?:recent\s+)?files\b/i
};
function detectGoogleIntent(text = '') {
  return Object.keys(GOOGLE_INTENT).find((k) => GOOGLE_INTENT[k].test(text)) || null;
}

async function api(name, url) {
  const token = await GOOGLE.accessToken(name);
  if (!token) return { notConnected: true };
  const r = await fetch(url, { headers: { Authorization: `Bearer ${token}` } });
  if (r.status === 401) return { notConnected: true };
  if (!r.ok) throw new Error(`Google ${name} request failed (${r.status})`);
  return { data: await r.json() };
}
const label = { gmail: 'Gmail', calendar: 'Google Calendar', drive: 'Google Drive' };
const notConnected = (name) => ({ executed: false, skill: name, providerConnected: false,
  message: `${label[name]} is not connected yet. Open the menu → Connectors → ${label[name]} → Connect securely, sign in, then ask again.` });

// "unread emails", "emails from today": narrow the inbox search with Gmail's own operators.
function gmailQuery(text = '') {
  const q = ['in:inbox'];
  if (/\bunread\b/i.test(text)) q.push('is:unread');
  if (/\btoday\b/i.test(text)) q.push('newer_than:1d');
  return q.join(' ');
}
async function gmail(text = '') {
  const query = gmailQuery(text);
  const list = await api('gmail', `https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=5&q=${encodeURIComponent(query)}`);
  if (list.notConnected) return notConnected('gmail');
  const ids = (list.data.messages || []).map((m) => m.id);
  if (!ids.length) return { executed: true, skill: 'gmail', speak: true, count: 0, message: query.includes('is:unread') ? 'You have no unread emails.' : query.includes('newer_than') ? 'No emails arrived today.' : 'Your inbox is empty.' };
  const rows = await Promise.all(ids.map(async (id) => {
    const m = await api('gmail', `https://gmail.googleapis.com/gmail/v1/users/me/messages/${id}?format=metadata&metadataHeaders=From&metadataHeaders=Subject`);
    const h = Object.fromEntries((m.data?.payload?.headers || []).map((x) => [x.name.toLowerCase(), x.value]));
    const from = String(h.from || 'Unknown').replace(/\s*<[^>]+>/, '').replace(/"/g, '');
    const unread = (m.data?.labelIds || []).includes('UNREAD') ? ' (unread)' : '';
    return `• ${from}: ${h.subject || '(no subject)'}${unread}`;
  }));
  const what = query.includes('is:unread') ? 'unread emails' : 'emails';
  return { executed: true, skill: 'gmail', speak: true, count: rows.length, message: `Your latest ${rows.length} ${what}:\n${rows.join('\n')}` };
}

function istDayRange(text) {
  const offset = 330 * 60000; // India time (UTC+5:30)
  const nowIst = new Date(Date.now() + offset);
  const day = Date.UTC(nowIst.getUTCFullYear(), nowIst.getUTCMonth(), nowIst.getUTCDate()) + (/\btomorrow\b/i.test(text) ? 86400000 : 0);
  return { from: new Date(day - offset), to: new Date(day - offset + 86400000), word: /\btomorrow\b/i.test(text) ? 'tomorrow' : 'today' };
}
async function calendar(text) {
  const { from, to, word } = istDayRange(text);
  const q = new URLSearchParams({ timeMin: from.toISOString(), timeMax: to.toISOString(), singleEvents: 'true', orderBy: 'startTime', maxResults: '10' });
  const r = await api('calendar', `https://www.googleapis.com/calendar/v3/calendars/primary/events?${q}`);
  if (r.notConnected) return notConnected('calendar');
  const items = r.data.items || [];
  if (!items.length) return { executed: true, skill: 'calendar', speak: true, message: `You have no events ${word}.` };
  const time = (e) => e.start?.dateTime ? new Date(e.start.dateTime).toLocaleTimeString('en-IN', { timeZone: 'Asia/Kolkata', hour: 'numeric', minute: '2-digit' }) : 'All day';
  return { executed: true, skill: 'calendar', speak: true, message: `Your events ${word}:\n${items.map((e) => `• ${time(e)} – ${e.summary || '(no title)'}`).join('\n')}` };
}

/** "search my drive for invoice" -> "invoice" (or '' for "show my drive files"). */
function driveSearchTerm(text = '') {
  return String(text).match(/\b(?:search|find|look\s+(?:for|up))\b.*?\bdrive\b\s+(?:for|named|called)\s+(.+)/i)?.[1]
    || String(text).match(/\b(?:files?|documents?|docs?)\s+(?:named|called|about|matching|with)\s+(.+)/i)?.[1]
    || String(text).match(/\b(?:find|search\s+for|look\s+for)\s+(.+?)\s+(?:in|on)\s+(?:my\s+)?(?:google\s+)?drive\b/i)?.[1] || '';
}
// Drive's query language puts the term in single quotes, so quotes and backslashes in it are escaped.
const driveLiteral = (term) => term.replace(/\\/g, '\\\\').replace(/'/g, "\\'");
async function drive(text = '') {
  const term = driveSearchTerm(text).trim().replace(/^["“']+|["”'?.!]+$/g, '').slice(0, 100);
  const q = new URLSearchParams({ pageSize: '5', orderBy: 'modifiedTime desc', fields: 'files(name,modifiedTime)', q: term ? `trashed = false and name contains '${driveLiteral(term)}'` : 'trashed = false' });
  const r = await api('drive', `https://www.googleapis.com/drive/v3/files?${q}`);
  if (r.notConnected) return notConnected('drive');
  const files = r.data.files || [];
  if (!files.length) return { executed: true, skill: 'drive', message: term ? `No Drive files match “${term}”.` : 'No files found in your Drive.' };
  return { executed: true, skill: 'drive', query: term || undefined, message: `${term ? `Drive files matching “${term}”` : 'Your recent Drive files'}:\n${files.map((f) => `• ${f.name} (${new Date(f.modifiedTime).toLocaleDateString('en-IN')})`).join('\n')}` };
}

async function answerGoogle(name, text) {
  try {
    if (name === 'gmail') return await gmail(text);
    if (name === 'calendar') return await calendar(text);
    if (name === 'drive') return await drive(text);
  } catch (e) {
    return { executed: false, skill: name, unavailable: true, message: `${label[name]} did not answer right now. Please try again. Nothing was changed.` };
  }
  return null;
}
/** True when a Google account is saved for this provider (no network call). */
async function isConnected(name) {
  try { return Boolean(await GOOGLE.secureTokenStore.get(name)); }
  catch (e) { console.error(`${label[name] || name} token could not be read:`, e.message); return false; }
}
// Day Organizer: today's events plus unread email, from whichever of the two is connected. Nothing is invented.
async function dayPlan() {
  const [cal, mail] = await Promise.all([isConnected('calendar'), isConnected('gmail')]);
  if (!cal && !mail) return null;
  const [events, inbox] = await Promise.all([cal ? answerGoogle('calendar', 'today') : null, mail ? answerGoogle('gmail', 'unread') : null]);
  const parts = ['Here is your day.'];
  if (events) parts.push(events.message);
  else parts.push('Google Calendar is not connected, so I can’t see your events.');
  if (inbox) parts.push(inbox.message);
  else parts.push('Gmail is not connected, so I can’t see your email.');
  if (inbox && inbox.count) parts.push(`Suggestion: set aside a short slot${events && /no events/.test(events.message) ? '' : ' between events'} to answer the ${inbox.count} unread email${inbox.count > 1 ? 's' : ''}.`);
  return { executed: true, skill: 'dayOrganizer', action: 'plan_day', speak: true, sendsMessages: false, schedules: false, message: parts.join('\n\n') };
}
module.exports = { detectGoogleIntent, answerGoogle, isConnected, dayPlan, driveSearchTerm, driveLiteral, gmailQuery, GOOGLE_INTENT };
