'use strict';
// Telegram: voice notes, photos and other media count as messages, and names in any script are kept,
// so a Hindi name is looked up instead of turning into "" and going to the owner. No real network is used.
const assert = require('node:assert/strict');

process.env.TELEGRAM_BOT_TOKEN = 'test-token';
process.env.TELEGRAM_CHAT_ID = '999';
delete process.env.TELEGRAM_CONTACTS;
delete process.env.REDIS_URL;
const T = require('../backend/telegram.js');

let updates = [];
global.fetch = async (url) => {
  assert.match(String(url), /^https:\/\/api\.telegram\.org\/bottest-token\/getUpdates$/);
  const result = updates; updates = [];
  return { status: 200, json: async () => ({ ok: true, result }) };
};
const msg = (id, extra) => ({ update_id: id, message: Object.assign({ chat: { id: 100 + id, type: 'private' }, from: { first_name: `P${id}` } }, extra) });

(async () => {
  // clean(): letters and marks of every script stay; symbols go.
  assert.equal(T.clean('सीता'), 'सीता');
  assert.equal(T.clean('రవి!'), 'రవి');
  assert.equal(T.clean('Ravi  Kumar'), 'ravi kumar');
  assert.equal(T.clean('@ravik'), 'ravik');
  assert.equal(T.clean('?!.'), '');

  // Media messages.
  assert.equal(T.messageText({ voice: {} }), '[voice note]');
  assert.equal(T.messageText({ photo: [{}], caption: 'look' }), '[photo] look');
  assert.equal(T.messageText({ video: {} }), '[video]');
  assert.equal(T.messageText({ document: {}, caption: 'bill' }), '[document] bill');
  assert.equal(T.messageText({ sticker: { emoji: '👍' } }), '[sticker] 👍');
  assert.equal(T.messageText({ text: 'hi' }), 'hi');
  assert.equal(T.messageText({}), '');

  updates = [msg(1, { voice: { duration: 3 } }), msg(2, { photo: [{}], caption: 'new car' }), msg(3, { text: 'hello' }),
    msg(4, { text: '/start' }), msg(5, { sticker: {} }), msg(6, { from: { first_name: 'सीता' }, text: 'नमस्ते' })];
  const read = await T.readMessages();
  assert.match(read.message, /You have 5 new Telegram messages/);
  assert.match(read.message, /P1: \[voice note\]/);
  assert.match(read.message, /P2: \[photo\] new car/);
  assert.match(read.message, /P5: \[sticker\]/);
  assert.doesNotMatch(read.message, /\/start/);
  assert.match((await T.readMessages()).message, /no new Telegram messages/);

  // A Hindi name finds that person; a name that cleans to nothing is refused, never resolved to the owner.
  assert.deepEqual(await T.findRecipient('सीता'), { id: '106', label: 'सीता' });
  assert.equal(await T.findRecipient('?!'), null);
  assert.equal(await T.findRecipient('😀'), null);
  assert.deepEqual(await T.findRecipient('me'), { id: '999', label: 'you' });
  assert.equal(await T.findRecipient('nobody here'), null);

  // The send command: a symbol-only name asks for a name and sends nothing.
  process.env.JARVIS_PERSONAL_KEY = 'k'.repeat(40);
  const P = require('../backend/personal-connectors.js');
  const refused = await P.handle({ text: 'send telegram to 😀 saying hi' }, 'k'.repeat(40));
  assert.equal(refused.executed, false);
  assert.equal(refused.needsConfirmation, undefined);
  assert.match(refused.message, /couldn’t tell who to send it to.*Nothing was sent\./);
  const hindi = await P.handle({ text: 'send telegram to सीता saying नमस्ते' }, 'k'.repeat(40));
  assert.equal(hindi.needsConfirmation, true);
  assert.match(hindi.message, /to सीता: “नमस्ते”/);
  console.log('telegram tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
