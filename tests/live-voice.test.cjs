'use strict';
// The spoken conversation appears in the chat while it is spoken (frontend/live-voice.js): "Hey Jarvis" commands, the app's
// real-time talk behind the microphone button, and the page's own voice chat. A made-up page and app: no browser, no network.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const source = fs.readFileSync(path.join(__dirname, '..', 'frontend', 'live-voice.js'), 'utf8');

/** As much of a page as live-voice.js uses. */
function element(tag) {
  const e = { tag, className: '', children: [], parentNode: null, own: '', attributes: {} };
  Object.defineProperties(e, {
    textContent: { get: () => e.own + e.children.map((c) => c.textContent).join(''), set: (t) => { e.own = String(t); e.children = []; } },
    lastElementChild: { get: () => e.children[e.children.length - 1] || null },
    isConnected: { get: () => { let up = e; while (up.parentNode) up = up.parentNode; return up.tag === 'body'; } },
  });
  const names = () => new Set(e.className.split(' ').filter(Boolean));
  const change = (f) => { const n = names(); f(n); e.className = [...n].join(' '); };
  e.classList = { add: (c) => change((n) => n.add(c)), remove: (c) => change((n) => n.delete(c)), contains: (c) => names().has(c), toggle: (c, on) => change((n) => (on ? n.add(c) : n.delete(c))) };
  e.setAttribute = (k, v) => { e.attributes[k] = v; };
  e.insertBefore = (child, before) => { child.parentNode = e; e.children.splice(before ? e.children.indexOf(before) : e.children.length, 0, child); };
  e.append = (...all) => all.forEach((c) => e.insertBefore(c, null));
  e.remove = () => { e.parentNode.children.splice(e.parentNode.children.indexOf(e), 1); e.parentNode = null; };
  e.querySelectorAll = (css) => e.children.flatMap((c) => [...(c.classList.contains(css.slice(1)) ? [c] : []), ...c.querySelectorAll(css)]);
  return e;
}

function page(app) {
  const body = element('body'), chat = element('section'), win = new EventTarget();
  body.append(chat);
  win.JarvisNative = app;
  const document = { body, createElement: element, getElementById: (id) => (id === 'chat' ? chat : null) };
  new Function('window', 'document', source)(win, document);
  const status = [];
  let hushed = 0;
  win.KalkiLiveVoice.connect({ status: (message, active, now) => status.push({ message, active, now }), hush: () => { hushed++; } });
  const send = (name) => (detail) => { const e = new Event(name); e.detail = JSON.stringify(detail); win.dispatchEvent(e); };
  return {
    voice: send('jarvis-native-voice'), speech: send('jarvis-native-speech'), api: win.KalkiLiveVoice, status, chat, body, hushed: () => hushed,
    /** Each bubble: who, the words, and in [] what the voice hasn't said yet. * = still going on. */
    look: () => chat.children.map((b) => `${b.classList.contains('user') ? 'me' : 'J'}${b.classList.contains('live') ? '*' : ''}: ${b.children[1].textContent}${b.children[2].textContent ? `[${b.children[2].textContent}]` : ''}`),
  };
}

function anExchangeWhileItIsSpoken() {
  const p = page({});
  p.voice({ type: 'state', state: 'Listening', talk: false });
  assert.deepEqual(p.look(), [], 'nothing before the first word');
  p.voice({ type: 'words', text: 'turn on' });
  p.voice({ type: 'words', text: 'turn on the torch' });
  assert.deepEqual(p.look(), ['me*: turn on the torch'], 'one bubble that grows');
  assert.ok(p.body.classList.contains('has-conversation'), 'the welcome screen makes room');
  assert.equal(p.chat.children[0].attributes['aria-live'], 'off', 'a screen reader does not read out every word');
  p.voice({ type: 'heard', text: 'turn on the torch' });
  p.voice({ type: 'state', state: 'Thinking', talk: false });
  p.voice({ type: 'saying', text: 'The torch is on, Boss.', to: 9 });
  assert.deepEqual(p.look(), ['me*: turn on the torch', 'J*: The torch[ is on, Boss.]'], 'the voice is at "torch"');
  p.voice({ type: 'saying', text: 'Your battery is low, it has only 12 percent left.', to: 0 });
  assert.equal(p.look()[1], 'J*: The torch is on, Boss. [Your battery is low, it has only 12 percent left.]', 'the next sentence goes in the same bubble');
  p.voice({ type: 'saying', text: 'Your battery is low, it has only 12 percent left.', to: 43 });
  p.voice({ type: 'state', state: 'Waiting', talk: false });
  assert.deepEqual(p.look(), ['me: turn on the torch', 'J: The torch is on, Boss. Your battery is low, it has only 12 percent left.'], 'the last letters were spoken too');
  assert.deepEqual(p.status, [], '"Hey Jarvis" leaves the microphone button alone');
}

function everyCommandHasItsOwnBubble() {
  const p = page({});
  for (const t of ['scroll down', 'scroll down', 'go back']) {
    p.voice({ type: 'words', text: t });
    p.voice({ type: 'heard', text: t });
    p.voice({ type: 'state', state: 'Ready', talk: false }); // done without a word
  }
  assert.deepEqual(p.look(), ['me: scroll down', 'me: scroll down', 'me: go back']);
  p.voice({ type: 'saying', text: 'Time for your medicine, Boss.', to: -1 });
  assert.equal(p.look()[3], 'J*: Time for your medicine, Boss.', 'not an answer to the last command');
  p.voice({ type: 'words', text: ' .. ' });
  p.voice({ type: 'saying', text: '', to: 0 });
  p.voice({ type: 'nonsense' });
  assert.equal(p.look().length, 4, 'nothing for no words');
  for (let i = 0; i < 60; i++) { p.voice({ type: 'heard', text: `command ${i}` }); p.voice({ type: 'state', state: 'Ready', talk: false }); }
  assert.equal(p.look().length, 40, 'the page does not fill up');
  assert.equal(p.look()[39], 'me: command 59');
}

function realTimeTalk() {
  const calls = [];
  const app = { startTalk: () => { calls.push('start'); return true; }, stopTalk: () => calls.push('stop'), showsVoice: () => calls.push('shows') };
  const p = page(app);
  assert.deepEqual(calls.splice(0), ['shows'], 'the app needn\'t lay the words over this page');
  assert.equal(p.api.toggle(), true, 'the microphone button starts it');
  assert.equal(p.hushed(), 1, 'the page stops reading aloud');
  assert.deepEqual(p.status.pop(), { message: 'Listening… just talk. Tap ⏹ to stop.', active: true, now: 'listening' });
  const long = 'It is half past eight in London, Boss. It is cloudy there and about six degrees.';
  p.voice({ type: 'state', state: 'Ready', talk: true });
  p.voice({ type: 'words', text: 'What is the time' });
  p.voice({ type: 'state', state: 'Thinking', talk: true });
  assert.equal(p.status.pop().now, 'thinking');
  p.voice({ type: 'saying', text: long.slice(0, 40), to: 5 });
  assert.equal(p.status.pop().now, 'speaking');
  p.voice({ type: 'words', text: 'What is the time in London?' }); // the end of the question comes late
  p.voice({ type: 'saying', text: long, to: 30 });
  assert.deepEqual(p.look(), ['me*: What is the time in London?', `J*: ${long.slice(0, 30)}[${long.slice(30)}]`]);
  // The owner talks over the answer: what wasn't said stays dim, and the new question goes under it.
  p.voice({ type: 'state', state: 'Ready', talk: true });
  p.voice({ type: 'words', text: 'What is the time in London and Paris' });
  assert.deepEqual(p.look().slice(1), [`J: ${long.slice(0, 30)}[${long.slice(30)}]`, 'me*: What is the time in London and Paris']);
  p.voice({ type: 'saying', text: 'Half past nine in Paris.', to: 24 });
  p.voice({ type: 'words', text: 'Stop' }); // over the answer, before the app says it is quiet
  assert.deepEqual(p.look().slice(2), ['me: What is the time in London and Paris', 'J: Half past nine in Paris.', 'me*: Stop']);

  // A job: the owner's own words stay, not the ones Jarvis made of them for the phone.
  p.voice({ type: 'state', state: 'Ready', talk: true });
  p.voice({ type: 'words', text: 'టార్చ్ ఆన్ చెయ్యి' });
  p.voice({ type: 'heard', text: 'turn on the torch' });
  p.voice({ type: 'saying', text: 'The torch is on, Boss.', to: -1 });
  assert.deepEqual(p.look().slice(5), ['me*: టార్చ్ ఆన్ చెయ్యి', 'J*: The torch is on, Boss.']);

  // The service sent the answer before any of the owner's words: they go above it.
  p.voice({ type: 'state', state: 'Ready', talk: true });
  p.voice({ type: 'saying', text: 'Any time, Boss.', to: 3 });
  p.voice({ type: 'words', text: 'Thank you' });
  assert.deepEqual(p.look().slice(7), ['me*: Thank you', 'J*: Any[ time, Boss.]']);

  p.status.length = 0;
  p.voice({ type: 'state', state: 'Waiting', talk: false });
  assert.deepEqual(p.status, [{ message: 'Voice conversation stopped.', active: false, now: '' }], 'live mode ended by itself or by "stop live mode"');
  assert.equal(p.api.toggle(), true);
  assert.equal(p.api.toggle(), true, 'and the button ends it');
  assert.deepEqual(calls, ['start', 'start', 'stop']);
  assert.equal(p.status.pop().active, false);
  p.voice({ type: 'state', state: 'Ready', talk: true });
  assert.equal(p.status.pop().active, true, '"start live mode" said to Jarvis turns the button on');
}

function withoutRealTimeTalk() {
  for (const app of [undefined, {}, { startTalk: () => false }, { startTalk: () => { throw new Error('gone'); } }]) {
    const p = page(app);
    assert.equal(p.api.toggle(), false, 'the page listens itself');
    assert.deepEqual([p.status, p.hushed()], [[], 0]);
  }
  assert.equal(page(undefined).api.recognition(), null, 'a browser uses its own recognizer');
  assert.equal(page({ startListening() {}, speechAvailable: () => false }).api.recognition(), null);

  const calls = [], results = [];
  const p = page({ startListening: (l) => calls.push(l), stopListening: () => calls.push('stop'), speechAvailable: () => true });
  const rec = p.api.recognition();
  rec.onresult = (e) => results.push([e.results[0][0].transcript, e.results[0].isFinal]);
  rec.lang = 'te-IN';
  rec.start();
  p.speech({ type: 'partial', text: 'torch on' });
  p.speech({ type: 'result', text: 'torch on cheyyi' });
  rec.stop();
  assert.deepEqual(calls, ['te-IN', 'stop']);
  assert.deepEqual(results, [['torch on', false], ['torch on cheyyi', true]], 'the words so far, then all of them');
  p.api.words('torch on');
  assert.deepEqual(p.look(), ['me*: torch on']);
  p.api.clear();
  assert.deepEqual(p.look(), [], 'the chat shows the command itself then');
  assert.ok(!p.body.classList.contains('has-conversation'));
}

/** The app reads only the start of a long answer aloud, so the page hands it over as soon as that much has been written. */
function longAnswersAreReadWhileTheyAreWritten() {
  const script = fs.readFileSync(path.join(__dirname, '..', 'frontend', 'script.js'), 'utf8');
  const java = fs.readFileSync(path.join(__dirname, '..', 'android/app/src/main/java/com/growthos/jarvis/SayClean.java'), 'utf8');
  const early = Number(script.match(/if \(!spoken && text\.length > (\d+) && hasNativeTts\(\) && readsAloud\(\)\) \{ spoken = true; speak\(text\); \}/)[1]);
  const read = Number(java.match(/String forScreenReply\(String text\) \{ return shorten\(clean\(text\), 3, (\d+),/)[1]);
  assert.ok(early >= read + 100, 'what is read aloud must not change any more when the rest arrives (signs like ** are left out)');
  assert.match(script, /askGemini\(interaction, phoneAsk \? null : \(text\) =>/, 'an answer about the phone is checked first');
}

function thePageKeepsNothing() {
  assert.doesNotMatch(source, /localStorage|sessionStorage|indexedDB|fetch\(|addToMemory/, 'live words are not saved and go nowhere');
  const script = fs.readFileSync(path.join(__dirname, '..', 'frontend', 'script.js'), 'utf8'), index = fs.readFileSync(path.join(__dirname, '..', 'frontend', 'index.html'), 'utf8');
  assert.ok(index.indexOf('live-voice.js?v=') > 0 && index.indexOf('live-voice.js?v=') < index.indexOf('script.js?v=byok'), 'loaded before script.js, which connects it');
  assert.match(script, /KalkiLiveVoice\?\.connect\(\{ status: setVoiceModeStatus/);
}

anExchangeWhileItIsSpoken();
everyCommandHasItsOwnBubble();
realTimeTalk();
withoutRealTimeTalk();
longAnswersAreReadWhileTheyAreWritten();
thePageKeepsNothing();
console.log('live-voice: ok');
