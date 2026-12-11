'use strict';
// Telegram through the free official Bot API (https://core.telegram.org/bots/api).
// The bot token lives only in the server env (TELEGRAM_BOT_TOKEN), never in the app or repo.
// A bot can only message people who opened the bot and pressed Start first (Telegram rule).
const store = require('./token-storage');

const token = () => process.env.TELEGRAM_BOT_TOKEN || '';
const ownerChatId = () => process.env.TELEGRAM_CHAT_ID || '';
const configured = () => Boolean(token());

async function call(method, params = {}) {
  const r = await fetch(`https://api.telegram.org/bot${token()}/${method}`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(params)
  });
  const d = await r.json().catch(() => ({}));
  if (!d.ok) throw new Error(`Telegram ${method} failed: ${d.description || r.status}`);
  return d.result;
}

const clean = (s) => String(s || '').toLowerCase().replace(/[^a-z0-9ఀ-౿ ]/g, '').trim();

// Contacts: TELEGRAM_CONTACTS="ravi:123456,amma:987654" (set by you, trusted) plus people
// who messaged the bot (learned automatically from their messages).
function envContacts() {
  const out = {};
  for (const pair of String(process.env.TELEGRAM_CONTACTS || '').split(',')) {
    const [name, id] = pair.split(':').map((x) => x && x.trim());
    if (name && /^-?\d+$/.test(id || '')) out[clean(name)] = { id, name, trusted: true };
  }
  return out;
}
// Learned contacts are kept by Telegram chat id, so a stranger with the same first name never replaces someone.
// (Older saves were keyed by first name; they are re-keyed by id when read.)
async function learnedContacts() {
  let raw = {};
  try { raw = JSON.parse((await store.get('telegram:contacts')) || '{}'); } catch (e) { console.warn('Saved Telegram contacts are unreadable and are ignored:', e.message); }
  const out = {};
  for (const c of Object.values(raw && typeof raw === 'object' ? raw : {})) if (c && /^-?\d+$/.test(String(c.id))) out[String(c.id)] = c;
  return out;
}

// Pull new messages sent to the bot. Telegram keeps them for 24 hours.
async function fetchNew() {
  const offset = Number((await store.get('telegram:offset')) || 0);
  const updates = await call('getUpdates', { offset: offset || undefined, timeout: 0, limit: 50, allowed_updates: ['message'] });
  if (!updates.length) return [];
  await store.set('telegram:offset', String(updates[updates.length - 1].update_id + 1));
  const contacts = await learnedContacts();
  const msgs = [];
  for (const u of updates) {
    const m = u.message;
    if (!m || !m.chat || m.chat.type !== 'private') continue;
    const name = [m.from?.first_name, m.from?.last_name].filter(Boolean).join(' ') || m.from?.username || 'Someone';
    contacts[String(m.chat.id)] = { id: String(m.chat.id), name, firstName: m.from?.first_name || '', username: m.from?.username || '' };
    if (m.text && !m.text.startsWith('/start')) msgs.push({ from: name, text: m.text.slice(0, 500) });
  }
  await store.set('telegram:contacts', JSON.stringify(contacts));
  // Keep unread messages until you ask for them, even if a contact lookup fetched them first.
  const inbox = (await unread()).concat(msgs).slice(-20);
  await store.set('telegram:inbox', JSON.stringify(inbox));
  return msgs;
}
async function unread() {
  try { return JSON.parse((await store.get('telegram:inbox')) || '[]'); } catch { return []; }
}

async function readMessages() {
  await fetchNew();
  const msgs = await unread();
  await store.set('telegram:inbox', '[]');
  if (!msgs.length) return { executed: true, skill: 'telegram', speak: true, message: 'You have no new Telegram messages.' };
  const last = msgs.slice(-5);
  return { executed: true, skill: 'telegram', speak: true,
    message: `You have ${msgs.length} new Telegram message${msgs.length > 1 ? 's' : ''}${msgs.length > 5 ? '. Here are the last 5' : ''}:\n${last.map((m) => `• ${m.from}: ${m.text}`).join('\n')}` };
}

const contactLabel = (c) => (c.username ? `${c.name} (@${c.username})` : c.name);
// Returns { id, label }, { ambiguous: true, name, options: [labels] } when several people share the name, or null.
async function findRecipient(name) {
  const n = clean(name);
  if (!n || /^(me|myself|my self|my phone|nannu|naaku)$/.test(n)) return ownerChatId() ? { id: ownerChatId(), label: 'you' } : null;
  const trusted = envContacts();
  if (trusted[n]) return { id: trusted[n].id, label: trusted[n].name };
  try { await fetchNew(); } catch (e) { console.warn('Telegram contacts refresh failed, using saved contacts:', e.message); }
  const learned = Object.values(await learnedContacts());
  // "@ravik" or a full name picks one person; a first name may fit several.
  const exact = learned.filter((c) => clean(c.username) === n || clean(c.name) === n);
  const matches = exact.length ? exact : learned.filter((c) => clean(c.firstName) === n || clean(c.name).split(' ').includes(n));
  if (matches.length > 1) return { ambiguous: true, name, options: matches.slice(0, 5).map(contactLabel) };
  return matches.length ? { id: matches[0].id, label: contactLabel(matches[0]) } : null;
}

async function send(chatId, text) {
  await call('sendMessage', { chat_id: chatId, text });
}

module.exports = { configured, readMessages, findRecipient, send };
