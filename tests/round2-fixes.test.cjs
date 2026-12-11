'use strict';
// Everyday tools answer only clear asks; planning and writing requests get an AI answer; YouTube feed parsing,
// Drive search and Telegram contacts. Pure functions, no network.
const assert = require('node:assert/strict');
const T = require('../backend/everyday-tools.js');
const R = require('../frontend/command-router.js');
const brain = require('../backend/interaction-brain.js');
const YT = require('../backend/youtube-analytics.js');
const G = require('../backend/google-data.js');

// 1. Ordinary questions are not grabbed by a tool (they go to the AI), in the backend and the web app alike.
for (const said of ['how much time does it take to boil an egg', 'tell me about the history of time travel movies',
  'how to convert pdf to word', 'what does inr stand for', 'how do I roll a joint in rugby', 'tell me a funny story about a dog',
  'what time does the store open', 'how to use quotes in python', 'what temperature should I bake chicken at', 'convert 100 kgs to lbs',
  'how do I reset my gmail password']) {
  assert.equal(T.detectEverydayTool(said), null, said);
  assert.equal(R.detectEverydayTool(said), null, `web: ${said}`);
}
// Clear asks still work, and both copies agree.
const clear = { 'what time is it': 'time', 'what time is it in London': 'time', 'time in Dubai': 'time', "what's the time": 'time',
  'samayam enta': 'time', 'roll a dice': 'dice', 'flip a coin': 'dice', 'heads or tails': 'dice', 'tell me a joke': 'joke',
  'give me motivation': 'motivation', 'convert 100 usd to jpy': 'currency', 'how much is 100 dollars in rupees': 'currency',
  'exchange rate today': 'currency', 'generate a password of 8 characters': 'password', 'weather in hyderabad': 'weather' };
for (const [said, tool] of Object.entries(clear)) {
  assert.equal(T.detectEverydayTool(said), tool, said);
  assert.equal(R.detectEverydayTool(said), tool, `web: ${said}`);
}
assert.equal(T.explicit('time in Dubai', 'time'), true, 'a short time lookup is clear on its own');
assert.equal(R.isExplicitToolRequest('time in Dubai', 'time'), true);

// 2. Time in another city uses that city's zone; an unknown place goes to the AI instead of IST.
const at = new Date('2026-06-01T12:00:00Z');
assert.match(T.timeAnswer('what time is it in London', at).message, /^Time in London: .*1:00 pm \(Europe\/London\)\.$/i);
assert.match(T.timeAnswer('time in new york', at).message, /8:00 am.*America\/New_York/i);
assert.match(T.timeAnswer('what time is it in Tokyo now', at).message, /9:00 pm.*Asia\/Tokyo/i);
assert.match(T.timeAnswer('what time is it', at).message, /5:30 pm.*\(IST\)\.$/i);
const unknown = T.timeAnswer('time in Atlantis', at);
assert.deepEqual([unknown.executed, unknown.needsAI], [false, true]);

// 3. Password length: 1-3 digits, clamped to 8-64; a long number is not a length.
const pw = (said) => T.runLocalTool('password', said).message.match(/: (\S+)$/)[1].length;
assert.equal(pw('generate a password of 8 characters'), 8);
assert.equal(pw('generate a 16 character password'), 16);
assert.equal(pw('generate password 12345678'), 20);
assert.equal(pw('generate a password of 999 characters'), 64);
assert.equal(pw('generate a password of 3 characters'), 8);
assert.equal(pw(`generate password ${'9'.repeat(5000)}`), 20);

// 4. Currency: ISO codes and everyday words.
assert.deepEqual(T.parseCurrency('convert 100 usd to jpy'), { amount: 100, from: 'USD', to: 'JPY' });
assert.deepEqual(T.parseCurrency('how much is 100 dollars in rupees'), { amount: 100, from: 'USD', to: 'INR' });
assert.deepEqual(T.parseCurrency('convert 1,500 singapore dollars to euros'), { amount: 1500, from: 'SGD', to: 'EUR' });
assert.deepEqual(T.parseCurrency('50 dirhams in rs'), { amount: 50, from: 'AED', to: 'INR' });
assert.equal(T.parseCurrency('convert 100 kgs to lbs'), null);
assert.deepEqual(R.parseCurrency('convert 100 usd to jpy'), T.parseCurrency('convert 100 usd to jpy'));
console.log('everyday tool matching tests passed');

// 5. Planning and writing requests get an answer, not a calendar or recipient question.
for (const said of ['create a study schedule for my exams', 'make a workout schedule and add rest days', 'reply to this email politely',
  'plan a weekly meal schedule for me', 'write a reply to my landlord']) assert.equal(brain.clarificationFor(said), null, said);
const missing = brain.clarificationFor('schedule a meeting with Ravi');
assert.equal(missing.code, 'MISSING_TIME');
assert.doesNotMatch(missing.question, /not connected/i);
assert.equal(brain.clarificationFor('schedule a meeting with Ravi tomorrow at 5 pm'), null);
assert.equal(brain.clarificationFor('send a message').code, 'MISSING_RECIPIENT');
assert.equal(brain.analyze({ text: 'hi', profile: null, preferences: null }).ok, true);
console.log('interaction brain planning tests passed');

// 6. YouTube feed entries are parsed (the regex used to be double-escaped and never matched).
const now = Date.parse('2026-12-10T12:00:00Z');
const feed = `<?xml version="1.0"?><feed xmlns:yt="http://www.youtube.com/xml/schemas/2015"><title>GrowthOS Telugu</title>
<entry><id>yt:video:abc123XYZ_-</id><yt:videoId>abc123XYZ_-</yt:videoId><title>New AI tools in Telugu</title>
<published>2026-12-10T08:00:00+00:00</published><media:group><media:title>New AI tools in Telugu</media:title></media:group></entry>
<entry><yt:videoId>old000000000</yt:videoId><title>Old video</title><published>2026-11-01T08:00:00+00:00</published></entry></feed>`;
const videos = YT.parseFeed(feed, now - 86400000);
assert.equal(videos.length, 1);
assert.deepEqual([videos[0].videoId, videos[0].title, videos[0].url], ['abc123XYZ_-', 'New AI tools in Telugu', 'https://www.youtube.com/watch?v=abc123XYZ_-']);
assert.match(YT.summarizeReport({ ok: true, channel: { name: 'GrowthOS Telugu' }, uploads: [{ title: 'New AI tools in Telugu', views: 1200, likes: null, comments: 3 }] }), /1 new upload.*\n1\. New AI tools in Telugu: 1,200 views, 3 comments/);
assert.match(YT.summarizeReport({ ok: true, uploads: [] }), /no new uploads/);
assert.match(YT.summarizeReport({ ok: false, message: 'YouTube public analytics are temporarily unavailable.' }), /unavailable/);
console.log('YouTube analytics parser tests passed');

// 7. Drive search uses the words asked for, with quotes and backslashes escaped; Gmail narrows by unread/today.
assert.equal(G.driveSearchTerm('search my drive for invoice'), 'invoice');
assert.equal(G.driveSearchTerm('find budget 2026 in my google drive'), 'budget 2026');
assert.equal(G.driveSearchTerm('show my drive files'), '');
assert.equal(G.driveLiteral("o'brien \\ notes"), "o\\'brien \\\\ notes");
assert.equal(G.gmailQuery('show unread emails from today'), 'in:inbox is:unread newer_than:1d');
assert.equal(G.gmailQuery('check email'), 'in:inbox');
console.log('Google search tests passed');

// 8. Telegram: learned contacts are kept by chat id; two people named Ravi means asking which one; configured contacts win.
(async () => {
  process.env.TELEGRAM_BOT_TOKEN = 'test-token';
  const realFetch = global.fetch;
  let updates = [];
  global.fetch = async (url) => ({ status: 200, json: async () => (String(url).includes('getUpdates') ? { ok: true, result: updates.splice(0) } : { ok: true, result: {} }) });
  try {
    const store = require('../backend/token-storage.js');
    const TG = require('../backend/telegram.js');
    // An old save keyed by first name is still read.
    await store.set('telegram:contacts', JSON.stringify({ ravi: { id: '111', name: 'Ravi Kumar', username: 'ravik' } }));
    assert.deepEqual(await TG.findRecipient('ravi'), { id: '111', label: 'Ravi Kumar (@ravik)' });
    // A stranger also called Ravi messages the bot: the real Ravi is not replaced.
    updates = [{ update_id: 5, message: { chat: { id: 222, type: 'private' }, from: { first_name: 'Ravi', last_name: 'S', username: 'ravis' }, text: 'hi' } }];
    const both = await TG.findRecipient('ravi');
    assert.equal(both.ambiguous, true);
    assert.deepEqual(both.options.sort(), ['Ravi Kumar (@ravik)', 'Ravi S (@ravis)']);
    assert.deepEqual(await TG.findRecipient('@ravik'), { id: '111', label: 'Ravi Kumar (@ravik)' });
    assert.deepEqual(await TG.findRecipient('ravi s'), { id: '222', label: 'Ravi S (@ravis)' });
    process.env.TELEGRAM_CONTACTS = 'ravi:999';
    assert.deepEqual(await TG.findRecipient('ravi'), { id: '999', label: 'ravi' });
    delete process.env.TELEGRAM_CONTACTS;
    // The send command asks which Ravi instead of picking one.
    process.env.JARVIS_PERSONAL_KEY = 'k'.repeat(40);
    const P = require('../backend/personal-connectors.js');
    const ask = await P.handle({ text: 'send telegram to ravi saying hello' }, 'k'.repeat(40));
    assert.deepEqual([ask.executed, ask.ambiguous, ask.needsConfirmation], [false, true, undefined]);
    assert.match(ask.message, /more than one ravi.*@ravik.*@ravis|more than one ravi.*@ravis.*@ravik/i);
    console.log('Telegram contact tests passed');
  } finally {
    global.fetch = realFetch;
    delete process.env.TELEGRAM_BOT_TOKEN;
    delete process.env.JARVIS_PERSONAL_KEY;
  }
})().catch((e) => { console.error(e); process.exit(1); });
