'use strict';
// Wikipedia summaries (free, no API key). The subject can come after the word ("wikipedia taj mahal", "search wikipedia
// for X"), before it ("taj mahal wikipedia", "search charminar on wikipedia") or around it ("tell me about X from
// wikipedia"). When the exact title has no page, Wikipedia's own search (opensearch) picks the closest title.
const HOST = 'https://en.wikipedia.org';
const HEADERS = { headers: { 'user-agent': 'KALKI-wikipedia-tool/1.0' } };
const MAX_SUBJECT = 120;

const WIKI = '(?:wikipedia|wiki)';
// Words that ask for the page rather than name it: "search", "tell me about", "the page for", "what does ... say about".
const LEADING = /^(?:(?:please|hey|ok|okay|kalki|jarvis)\s+)*(?:(?:can|could|would)\s+you\s+)?(?:(?:search|look\s+up|find|show|tell|give|get|open|check|read|fetch|say|says|said)\s+(?:me\s+|us\s+)?)?(?:(?:the|a)\s+(?=(?:wikipedia|wiki|page|article|summary|entry|info|information|details)\b))?(?:(?:wikipedia|wiki)\s+)?(?:(?:page|article|summary|entry|info|information|details)\s+)?(?:(?:for|of|about|on)\s+)?/i;
const TRAILING = /\s+(?:(?:page|article|summary|entry|info|information|details|please)\s*)+$/i;
const ONLY_FILLER = /^(?:search|look\s+up|find|show|tell|give|get|open|check|read|fetch|page|article|summary|entry|info|information|details|please|say|says|me|about|for|on|of|the|a)?$/i;

function clean(subject) {
  let q = String(subject || '').replace(/[?.!,]+$/g, '').replace(/^["“']+|["”']+$/g, '').trim();
  for (let i = 0; i < 3; i++) q = q.replace(LEADING, '').replace(TRAILING, '').trim();
  return ONLY_FILLER.test(q) ? '' : q.slice(0, MAX_SUBJECT).trim();
}

/** The subject to look up: "taj mahal wikipedia" -> "taj mahal"; "tell me about X from wikipedia" -> "X"; or ''. */
function wikipediaSubject(text) {
  const t = String(text || '').replace(/\s+/g, ' ').trim();
  const patterns = [
    new RegExp(`\\b${WIKI}\\b[:\\s]+(?:search\\s+)?(?:for\\s+|about\\s+|on\\s+)?(.+)`, 'i'),
    new RegExp(`\\babout\\s+(.+?)\\s+(?:from|on|in|using|via)\\s+(?:the\\s+)?${WIKI}\\b`, 'i'),
    new RegExp(`^(.+?)\\s+(?:(?:from|on|in|using|via)\\s+)?(?:the\\s+)?${WIKI}\\b`, 'i')
  ];
  for (const p of patterns) {
    const m = t.match(p);
    const q = m ? clean(m[1]) : '';
    if (q) return q;
  }
  return '';
}

const pageUrl = (title) => `${HOST}/wiki/${encodeURIComponent(String(title).replace(/ /g, '_'))}`;
async function summary(fetchImpl, title) {
  const r = await fetchImpl(`${HOST}/api/rest_v1/page/summary/${encodeURIComponent(String(title).replace(/ /g, '_'))}`, HEADERS);
  if (r.status === 404) return null;
  if (!r.ok) throw new Error('page unavailable');
  return r.json();
}
/** The closest page title Wikipedia's own search finds, or ''. */
async function closestTitle(fetchImpl, q) {
  const r = await fetchImpl(`${HOST}/w/api.php?action=opensearch&search=${encodeURIComponent(q)}&limit=1&namespace=0&format=json`, HEADERS);
  if (!r.ok) throw new Error('search unavailable');
  const d = await r.json();
  const title = Array.isArray(d) && Array.isArray(d[1]) ? d[1][0] : '';
  return typeof title === 'string' ? title.trim() : '';
}

/** A Wikipedia answer for the words. Throws when Wikipedia can't be reached (the caller says it is unavailable). */
async function wikipediaAnswer(text, fetchImpl = (...args) => globalThis.fetch(...args)) {
  const tool = 'wikipedia';
  const q = wikipediaSubject(text);
  if (!q) return { executed: false, tool, message: 'Please tell me what to search on Wikipedia.' };
  let d = await summary(fetchImpl, q), title = q;
  if (!d) {
    const found = await closestTitle(fetchImpl, q);
    // Titles are case-sensitive after the first letter: "taj mahal" has no page, but the "Taj Mahal" that search finds does.
    if (found && found !== q) { d = await summary(fetchImpl, found); title = found; }
  }
  if (!d) return { executed: false, tool, notFound: true, message: `I couldn’t find a Wikipedia page called “${q}”. Try a different spelling or a shorter name.` };
  return {
    executed: true, tool, source: 'Wikipedia',
    message: d.extract ? `${d.title || title}: ${d.extract}` : 'Wikipedia page found, but its summary is unavailable.',
    url: d.content_urls?.desktop?.page || pageUrl(d.title || title)
  };
}

module.exports = { wikipediaAnswer, wikipediaSubject };
