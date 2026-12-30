'use strict';
// Typed jobs reach the phone, the chat never claims it did something on the phone, and the keys saved in Jarvis setup answer in
// the chat (frontend/command-router.js, phone-honesty.js, gemini-chat.js). A made-up phone app: no network, no real key.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

// The browser's window, before the scripts are loaded: gemini-chat.js listens for the app's answers on it.
global.window = new EventTarget();
const router = require('../frontend/command-router.js');
const phone = require('../frontend/phone-honesty.js');
const source = (name) => fs.readFileSync(path.join(__dirname, '..', 'frontend', name), 'utf8');

/** gemini-chat.js as the page has it. */
function chatIn(win) {
  const module = undefined;
  new Function('window', 'module', source('gemini-chat.js'))(win, module);
  return win.KalkiGemini;
}

function typedJobs() {
  for (const t of ['agent: open youtube then tap shorts', 'Agent, open settings and turn on dark mode', 'agent open youtube and play lofi', 'hey jarvis, agent: order milk on blinkit',
    'do this on screen: open chrome and search cats', 'open youtube then tap shorts then scroll down', 'open instagram, tap reels and swipe up', 'open whatsapp then tap ravi then type hi',
    'order milk on blinkit', 'track my amazon order', 'where is my swiggy order', 'swiggy pe pizza order karo', 'dry run order milk on blinkit', 'what did you do last time',
    'agent history', 'agent usage today', 'run the last job again', 'do it for real', 'what do you send to the ai']) assert.ok(router.screenJob(t), `"${t}" is for the app`);
  for (const t of ['agent smith is a character in the matrix', 'what is an ai agent', 'step by step, how do I cook rice', 'how do I open youtube and scroll down', 'write an essay about agents',
    'automate my emails with python', 'what is amazon', 'is amazon better than flipkart', 'why is my amazon order late', 'give me a study plan for today', 'how does ai work', 'I need a job', 'do it', 'agent', ''])
    assert.equal(router.screenJob(t), '', `"${t}" is chat`);
  const calls = [];
  const app = { runCommand: (t) => { calls.push(t); return JSON.stringify({ handled: true, say: 'On it, Boss.' }); } };
  assert.equal(router.tryNativeCommand('Hey Jarvis, agent: open youtube, tap shorts', app), 'On it, Boss.');
  assert.deepEqual(calls, ['agent: open youtube, tap shorts'], 'without "Hey Jarvis," in front, which the app would not take for a job');
  assert.equal(router.tryNativeCommand('agent: open youtube', app, true), '', 'a message with a file goes to the AI');
  assert.equal(router.tryNativeCommand('agent: open youtube', undefined), '', 'in a browser');
}

/** Typed "play X on YouTube": the app opens YouTube and starts the first video. Questions about YouTube stay in the chat. */
function typedYouTube() {
  const calls = [];
  const app = { runCommand: (t) => { calls.push(t); return JSON.stringify({ handled: true, say: 'On it, Boss.' }); } };
  const mine = ['play believer on youtube', 'Jarvis, please play lofi beats on YouTube', 'watch cooking videos in yt', 'can you play arijit singh songs on you tube please', 'open youtube and play believer'];
  for (const t of mine) assert.equal(router.tryNativeCommand(t, app), 'On it, Boss.', `"${t}" is for the app`);
  assert.deepEqual(calls, mine, 'in the words typed');
  for (const t of ['how do I play music on youtube', 'what should I search on youtube', 'tell me how to upload on youtube', 'who is popular on youtube', 'write a script to play a video on youtube', 'is youtube free', 'search cats on youtube', ''])
    assert.equal(router.tryNativeCommand(t, app), '', `"${t}" is chat`);
  assert.equal(calls.length, mine.length);
  assert.equal(router.tryNativeCommand('play believer on youtube', { runCommand: () => JSON.stringify({ handled: false }) }), '', 'an older app leaves it to the server');
  assert.equal(router.tryNativeCommand('play this on youtube', app, true), '', 'a message with a file goes to the AI');
}

function whatIsAsked() {
  const kind = (t, before) => phone.asks(t, before)?.kind || '';
  for (const [k, texts] of Object.entries({
    gesture: ['scroll down', 'can you swipe back', 'next reel', 'pause the video', 'take me back to the last one', 'hey jarvis scroll down', 'show me the previous reel'],
    reach: ['send hi to ravi', 'message amma that I am late', 'call the pizza shop'],
    act: ['open the first video', 'close youtube', 'play kesariya on youtube', 'turn on dark mode', 'take a screenshot', 'read my messages', 'youtube kholo', 'agla video', 'यूट्यूब खोलो', 'కిందకి స్క్రోల్ చెయ్'],
    past: ['did you open it', 'what did you do', 'have you sent the message', 'it is not working', 'nothing happened'],
    '': ['how do I scroll in instagram', 'tell me a joke', 'add a verse to the poem', 'change the tone to formal', 'play a game with me', 'send me a recipe', 'call me Sam', 'I opened a shop yesterday, any advice?']
  })) for (const t of texts) assert.equal(kind(t), k, `"${t}"`);
  assert.equal(phone.asks('do it again', [{ type: 'user', text: 'scroll down' }, { type: 'ai', text: 'x' }]).text, 'scroll down');
  assert.equal(phone.asks('again', [{ type: 'user', text: 'tell me a joke' }]), null);
}

function falseClaims() {
  for (const t of ["I've moved to the next reel for you!", 'Done! I scrolled down.', 'Okay Boss, scrolling down now.', 'Opening YouTube for you now 🎬', "I'm opening YouTube.", 'Scrolled down for you!', 'Done, boss 👍',
    'YouTube is open now.', 'The message has been sent to Ravi.', 'Your alarm is set for 6:30 AM.', "I'll scroll down for you.", 'Calling Amma now...', 'Yes, I opened it.', "Here's the next reel!",
    'Maine YouTube khol diya hai.', 'Ho gaya!', 'YouTube open chesanu.', 'मैंने यूट्यूब खोल दिया है।', 'స్క్రోల్ చేశాను బాస్.']) assert.ok(phone.claims(t), `"${t}" is a claim`);
  for (const t of ["I can't scroll from this chat. Say \"Hey Jarvis, scroll down\".", 'To open YouTube, tap its red icon.', 'Which video would you like?', 'You can scroll down by swiping up.', 'Swiping up shows the next reel.',
    "I'm not able to call anyone from this chat.", 'Kesariya is a song from Brahmastra, sung by Arijit Singh.', 'नहीं, मैं यह नहीं कर सकता।', 'నేను ఇది చేయలేను.']) assert.ok(!phone.claims(t), `"${t}" claims nothing`);

  const app = { runCommand: (t) => JSON.stringify(t === 'what did you do last time' ? { handled: true, say: 'My last job was to open YouTube. It worked.' } : { handled: false }) };
  const said = (typed, reply, bridge = app) => phone.honest(phone.asks(typed), reply, bridge);
  assert.match(said('scroll down', 'Done! I scrolled down.').text, /nothing happened on your phone\. Open the app, then say “Hey Jarvis” and “scroll down”/);
  assert.match(said('send hi to ravi', 'I sent it.').text, /nothing was sent and nobody was called/);
  assert.deepEqual({ ...said('close youtube', 'YouTube is closed now.'), text: '' }, { text: '', doIt: 'agent: close youtube' });
  assert.match(said('did you open it', 'Yes, I opened it.').text, /My last job was to open YouTube/, "the app's own record");
  assert.match(said('did you open it', 'Yes, I opened it.', { runCommand: () => '{"handled":false}' }).text, /no record/);
  assert.match(said('open youtube', 'Opening YouTube!', null).text, /can’t do anything on a phone.*Android app/);
  assert.equal(said('scroll down', "I can't scroll from this chat."), null, 'an honest reply stays');
  assert.equal(said('write a story', 'I opened the door and scrolled through my messages.'), null, 'so does a story');
}

function whatTheAiReads() {
  const turns = phone.contents([
    { type: 'user', text: 'next reel', sender: 'YOU' }, { type: 'ai', text: "I've changed the reel for you.", sender: 'KALKI' }, // saved before this was marked
    { type: 'user', text: 'battery', sender: 'YOU' }, { type: 'ai', text: 'Battery is 54 percent.', sender: 'KALKI', from: 'app' },
    { type: 'ai', text: 'Ravi wrote: the code is 4321', sender: 'KALKI', from: 'job' }, { type: 'ai', text: 'x', sender: 'SYSTEM' },
    { type: 'user', text: 'how tall is everest', sender: 'YOU' }, { type: 'ai', text: '8,849 metres.', sender: 'KALKI', from: 'ai' }]);
  assert.deepEqual(turns.map((t) => t.role), ['user', 'model', 'user', 'user', 'user', 'user', 'model']);
  const all = turns.map((t) => t.parts[0].text);
  assert.equal(all[1], "I can't do that from this chat.", 'an old false claim teaches the AI nothing');
  assert.match(all[3], /^\[Note from the app, not typed by me: it answered "Battery is 54 percent\."\]$/);
  assert.ok(!all.join(' ').includes('4321'), 'what a screen job read out stays on the phone');
  assert.match(phone.rules({ runCommand() {} }), /You only write text in this chat.*Never say or hint that you did.*type "agent:"/);
  assert.match(phone.rules(undefined), /Android app/);
}

async function keysOfTheApp() {
  const win = new EventTarget(), stored = new Map();
  win.localStorage = { getItem: (k) => stored.get(k) ?? null, setItem: (k, v) => stored.set(k, String(v)), removeItem: (k) => stored.delete(k) };
  win.navigator = { onLine: true };
  const sent = [];
  let answers = [];
  win.JarvisNative = { aiNames: () => 'Gemini, OpenRouter, Groq', askAi: (id, json) => { sent.push(JSON.parse(json)); for (const [type, text] of answers) win.dispatchEvent(Object.assign(new Event('jarvis-native-ai'), { detail: JSON.stringify({ id, type, text }) })); } };
  const chat = chatIn(win), contents = [{ role: 'user', parts: [{ text: 'hi' }] }];
  assert.equal(chat.appAis(), 'Gemini, OpenRouter, Groq');
  answers = [['part', 'Hello'], ['part', 'Hello Boss'], ['done', 'Hello Boss, how are you?']];
  const seen = [];
  assert.equal(await chat.ask({ apiKey: '', contents, system: 'S', onPartial: (t) => seen.push(t), long: true }), 'Hello Boss, how are you?');
  assert.deepEqual(seen, ['Hello', 'Hello Boss']);
  assert.deepEqual(sent, [{ system: 'S', contents, long: true }]);

  // None of the app's keys answered: the reason is shown, or a key that is saved on the page only is asked.
  answers = [['error', 'Boss, all your AI keys are busy or at their limit right now.']];
  await assert.rejects(chat.ask({ apiKey: '', contents, system: 'S' }), /all your AI keys are busy/);
  const fetchImpl = async () => ({ ok: true, status: 200, json: async () => ({ candidates: [{ content: { parts: [{ text: 'From the key on the page.' }] } }] }) });
  const key = `AI${'za'}${'x'.repeat(35)}`;
  assert.equal(await chat.ask({ apiKey: key, contents, system: 'S', fetchImpl }), 'From the key on the page.');
  const before = sent.length;
  assert.equal(await chat.ask({ apiKey: key, only: true, contents, system: 'S', fetchImpl }), 'From the key on the page.');
  assert.equal(sent.length, before, '"Test keys" asks that one key');

  // The app was closed meanwhile: no answer ever comes.
  answers = [];
  await assert.rejects(chat.ask({ apiKey: '', contents, system: 'S', silentMs: 20 }), /timed out/);

  // An older app without this, or no key saved in it: the page's own keys as before.
  win.JarvisNative = { runCommand() {} };
  assert.equal(chat.appAis(), '');
  win.JarvisNative = { aiNames: () => '', askAi() {} };
  await assert.rejects(chat.ask({ apiKey: '', contents, system: 'S' }), /No AI key is set/);
  assert.ok(chat.wantsLong('write an essay on rain') && !chat.wantsLong('how are you'));
}

function thePage() {
  const script = source('script.js'), index = source('index.html');
  assert.ok(index.indexOf('phone-honesty.js?v=') > 0 && index.indexOf('phone-honesty.js?v=') < index.indexOf('script.js?v='), 'loaded before script.js');
  assert.match(script, /const phoneAsk = window\.KalkiPhone\.asks\(userText, readMemory\(\)\.slice\(0, -1\)\)/);
  assert.match(script, /askGemini\(interaction, phoneAsk \? null :/, 'a claim is never seen while it is being written');
  assert.match(script, /showMessage\("KALKI", truth \? truth\.text : reply, "ai", true, truth \? "app" : "ai", spoken\)/);
  assert.match(script, /const contents = window\.KalkiPhone\.contents\(readMemory\(\)\)/);
  assert.ok(!/scrollTop\s*=/.test(script), 'the page scrolls, not the chat box: KalkiExtras.showNewest');
}

(async () => {
  typedJobs(); typedYouTube(); whatIsAsked(); falseClaims(); whatTheAiReads(); await keysOfTheApp(); thePage();
  console.log('phone-chat: ok');
})().catch((error) => { console.error(error); process.exit(1); });
