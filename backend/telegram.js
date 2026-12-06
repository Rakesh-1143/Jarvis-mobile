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
async function learnedContacts() {
  try { return JSON.parse((await store.get('telegram:contacts')) || '{}'); } catch { return {}; }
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
    contacts[clean(m.from?.first_name || name)] = { id: String(m.chat.id), name, username: m.from?.username || '' };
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

// Returns { id, label } or null.
async function findRecipient(name) {
  const n = clean(name);
  if (!n || /^(me|myself|my self|my phone|nannu|naaku)$/.test(n)) return ownerChatId() ? { id: ownerChatId(), label: 'you' } : null;
  const trusted = envContacts();
  if (trusted[n]) return { id: trusted[n].id, label: trusted[n].name };
  try { await fetchNew(); } catch (e) { console.warn('Telegram contacts refresh failed, using saved contacts:', e.message); }
  const learned = await learnedContacts();
  const hit = learned[n] || Object.values(learned).find((c) => clean(c.name).split(' ').includes(n));
  return hit ? { id: hit.id, label: hit.username ? `${hit.name} (@${hit.username})` : hit.name } : null;
}

async function send(chatId, text) {
  await call('sendMessage', { chat_id: chatId, text });
}

module.exports = { configured, readMessages, findRecipient, send };
