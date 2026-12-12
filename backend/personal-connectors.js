'use strict';
// Voice commands for Telegram and Notion.
// Safety rules:
// 1. Every call needs your personal key (JARVIS_PERSONAL_KEY), so strangers can't use your bot or read your notes.
// 2. A Telegram message is NEVER sent right away. KALKI reads it back and waits for "yes".
const crypto = require('node:crypto');
const TELEGRAM = require('./telegram');
const NOTION = require('./notion');

const INTENTS = {
  telegramRead: /\b(?:read|check|show|any|get|open|new|latest|unread)\b.*\btelegram\b|\btelegram\b.*\b(?:messages|inbox|chats)\b/i,
  telegramSend: /\b(?:send|message|text|tell|reply)\b.*\btelegram\b|\btelegram\b.*\b(?:saying|that says|to)\b/i,
  notionCreate: /\b(?:create|add|make|save|write|new|note down|jot)\b.*\bnotion\b|\bnotion\b.*\b(?:saying|that says)\b/i,
  notionRead: /\bread\b.*\bnotion\b/i,
  notionSearch: /\b(?:search|find|look up|show|list|my|latest|recent)\b.*\bnotion\b|\bnotion\b.*\b(?:notes|pages)\b/i
};
// "how do I use telegram to share files", "is notion free": a question about the app, for the AI to answer.
// A question about your own messages or notes ("do I have any new telegram messages?") is still a command.
const QUESTION = /^\s*(?:how|what|what's|whats|why|when|where|which|who|is|are|does|do|did|can|could|should|will|would|explain)\b/i;
const ABOUT_THE_APP = /^\s*(?:how(?!\s+many)|why|explain)\b/i;
const YOURS = /\b(?:my|any|new|unread|latest|recent)\b/i;
const isQuestionAboutApp = (text) => QUESTION.test(text) && (ABOUT_THE_APP.test(text) || !YOURS.test(text));
function detect(text = '') {
  text = String(text || '');
  if (isQuestionAboutApp(text)) return null;
  // Read before send: "check my telegram messages" must never become a send.
  if (INTENTS.telegramRead.test(text) && !/\b(?:send|saying|tell)\b/i.test(text)) return 'telegramRead';
  return ['telegramSend', 'notionCreate', 'notionRead', 'notionSearch'].find((k) => INTENTS[k].test(text)) || null;
}

const PENDING = new Map(); // confirmId -> { chatId, label, text, expires }
const CONFIRM_MS = 2 * 60 * 1000;

// A short personal key could be guessed; such a key is refused (with one log line) until it is replaced.
const MIN_KEY_LENGTH = 24;
let warnedShortKey = false;
function keyOk(given) {
  const real = process.env.JARVIS_PERSONAL_KEY || '';
  if (real && real.length < MIN_KEY_LENGTH) {
    if (!warnedShortKey) { warnedShortKey = true; console.error(`JARVIS_PERSONAL_KEY is shorter than ${MIN_KEY_LENGTH} characters, so it is not accepted. Set a longer random key.`); }
    return false;
  }
  if (!real || !given) return false;
  const a = crypto.createHash('sha256').update(String(given)).digest();
  const b = crypto.createHash('sha256').update(real).digest();
  return crypto.timingSafeEqual(a, b);
}

const trimEnd = (s) => String(s || '').trim().replace(/^["“']|["”'.!?]+$/g, '').trim();

// "send telegram to ravi saying hello", "telegram message to me that I reached", "tell ravi on telegram hello"
function parseSend(text) {
  const t = text.replace(/\b(?:a\s+)?telegram(?:\s+message)?\b/i, 'TG').replace(/\s+/g, ' ');
  let m = t.match(/\bto\s+(.+?)\s+(?:on\s+TG\s+)?(?:saying|that says|that|with|:)\s+(.+)$/i)
    || t.match(/\b(?:tell|message|text)\s+(.+?)\s+on\s+TG\s+(?:saying|that|:)?\s*(.+)$/i)
    || t.match(/\bTG\s+(?!saying\b)(\w+)\s+(?:saying|that|:)\s+(.+)$/i);
  if (m) return { to: trimEnd(m[1].replace(/\b(?:on\s+)?TG\b/i, '')), message: trimEnd(m[2]) };
  m = t.match(/\b(?:saying|that says|:)\s+(.+)$/i);
  return { to: 'me', message: m ? trimEnd(m[1]) : '' };
}

// "create a notion note saying buy milk", "add to notion titled Ideas saying build a bot"
function parseNote(text) {
  const t = text.replace(/\s+/g, ' ').trim();
  const titled = t.match(/\b(?:titled|called|named)\s+(.+?)\s+(?:saying|with|that says|:)\s+(.+)$/i);
  if (titled) return { title: trimEnd(titled[1]), content: trimEnd(titled[2]) };
  // "add buy milk to notion", "note down call the bank in notion", "save my packing list in notion"
  const into = t.match(/^(?:please\s+)?(?:add|save|note\s+down|jot\s+down|write\s+down|write|put|keep)\s+(.+?)\s+(?:to|in|into|on)\s+(?:my\s+)?notion(?:\s+(?:notes?|pages?))?\s*[.!]?$/i);
  const m = t.match(/\b(?:saying|that says|:)\s+(.+)$/i)
    || (into && [into[0], into[1].replace(/^(?:a\s+)?(?:new\s+)?(?:note|page)\s+(?:about|on|saying|that)\s+/i, '')])
    || t.match(/\babout\s+(.+)$/i) || t.match(/\bnotion\b(?:\s+(?:note|page))?\s+(?!saying\b)(.+)$/i);
  const content = trimEnd(m?.[1] || '');
  const words = content.split(/\s+/);
  return { title: words.slice(0, 8).join(' ') + (words.length > 8 ? '…' : ''), content };
}
function parseQuery(text) {
  // "find groceries in notion", "search for trip ideas in my notion", "look up recipes on notion"
  const inNotion = text.match(/\b(?:find|search(?:\s+for)?|look\s+(?:up|for))\s+(.+?)\s+(?:in|on|from)\s+(?:my\s+)?notion\b/i);
  if (inNotion) return trimEnd(inNotion[1].replace(/^(?:my\s+)?(?:notes?|pages?)\s+(?:about|on|for|called|titled|named)\s+/i, ''))
    .replace(/^(?:my\s+)?(?:notes?|pages?)$/i, '');
  const m = text.match(/\b(?:for|about|on|called|titled|named)\s+(.+?)(?:\s+(?:in|on|from)\s+(?:my\s+)?notion)?$/i)
    || text.match(/\bnotion(?:\s+(?:notes?|pages?)\b)?\s*(?:for|about)?\s*(.+)$/i);
  const q = trimEnd(m?.[1] || '').replace(/\b(?:my\s+)?notion\b/i, '').replace(/^(?:notes?|pages?)$/i, '').trim();
  return q;
}

const notReady = (skill, what) => ({ executed: false, skill, providerConnected: false,
  message: `${skill === 'telegram' ? 'Telegram' : 'Notion'} is not set up yet. Add ${what} in Render → Environment. Nothing was done.` });

async function handle(body, personalKey) {
  const text = String(body.text || '').trim();
  const intent = body.confirmId ? 'confirm' : detect(text);
  if (!intent) return null;
  const skill = intent.startsWith('notion') ? 'notion' : 'telegram';
  if (!process.env.JARVIS_PERSONAL_KEY) return { executed: false, skill, message: 'For safety, Telegram and Notion need JARVIS_PERSONAL_KEY set on the server first. Nothing was done.' };
  if (!keyOk(personalKey)) return { executed: false, skill, needsPersonalKey: true, message: 'Please add your personal key: open the menu → Connectors → Personal key. Nothing was done.' };
  try {
    if (intent === 'confirm') {
      const p = PENDING.get(String(body.confirmId)); PENDING.delete(String(body.confirmId));
      if (!p || p.expires < Date.now()) return { executed: false, skill, speak: true, message: 'That message expired, so I did not send it. Please ask again.' };
      if (body.confirm !== true) return { executed: false, skill, speak: true, message: 'Okay, cancelled. Nothing was sent.' };
      await TELEGRAM.send(p.chatId, p.text);
      return { executed: true, skill, speak: true, message: `Sent on Telegram to ${p.label}.` };
    }
    if (skill === 'telegram' && !TELEGRAM.configured()) return notReady('telegram', 'TELEGRAM_BOT_TOKEN');
    if (skill === 'notion' && !NOTION.configured()) return notReady('notion', 'NOTION_TOKEN');
    if (intent === 'telegramRead') return await TELEGRAM.readMessages();
    if (intent === 'telegramSend') {
      const { to, message } = parseSend(text);
      if (!message) return { executed: false, skill, speak: true, message: 'What should I say? Try: send Telegram to Ravi saying I will be late.' };
      // A name made only of emoji or symbols cleans to "": ask for a name instead of guessing (never the owner).
      if (!TELEGRAM.clean(to)) return { executed: false, skill, speak: true, message: `I couldn’t tell who to send it to. Say a name, for example: send Telegram to Ravi saying ${message}. Nothing was sent.` };
      const r = await TELEGRAM.findRecipient(to);
      if (!r) return { executed: false, skill, speak: true, message: /^(me|myself)$/i.test(to)
        ? 'I don’t know your Telegram chat yet. Add TELEGRAM_CHAT_ID on the server. Nothing was sent.'
        : `I can’t find ${to} on Telegram. Ask ${to} to open your Jarvis bot and press Start, then try again. Nothing was sent.` };
      if (r.ambiguous) return { executed: false, skill, speak: true, ambiguous: true, options: r.options,
        message: `I know more than one ${to} on Telegram: ${r.options.join(', ')}. Which one? Say it with their @username, for example: send Telegram to @username saying ${message}. Nothing was sent.` };
      const confirmId = crypto.randomBytes(16).toString('hex');
      PENDING.set(confirmId, { chatId: r.id, label: r.label, text: message.slice(0, 4000), expires: Date.now() + CONFIRM_MS });
      for (const [id, p] of PENDING) if (p.expires < Date.now()) PENDING.delete(id);
      return { executed: false, skill, speak: true, needsConfirmation: true, confirmId, expiresInSeconds: CONFIRM_MS / 1000,
        message: `Send this Telegram message to ${r.label}: “${message}”? Say yes to send, or no to cancel.` };
    }
    if (intent === 'notionCreate') {
      const { title, content } = parseNote(text);
      if (!content) return { executed: false, skill, speak: true, message: 'What should the note say? Try: create a Notion note saying buy milk.' };
      return await NOTION.createNote(title, content);
    }
    if (intent === 'notionRead') {
      const q = parseQuery(text);
      // "read my notion notes": no particular note was named, so list the latest ones.
      return q ? await NOTION.readNote(q) : await NOTION.searchNotes('');
    }
    return await NOTION.searchNotes(parseQuery(text));
  } catch (error) {
    console.error(`${skill} error:`, error.message);
    return { executed: false, skill, unavailable: true, message: `${skill === 'telegram' ? 'Telegram' : 'Notion'} did not answer right now (${error.message}). Nothing was changed.` };
  }
}

module.exports = { detect, handle, keyOk, MIN_KEY_LENGTH, parseSend, parseNote, parseQuery, configured: { telegram: TELEGRAM.configured, notion: NOTION.configured } };
