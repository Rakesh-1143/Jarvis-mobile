'use strict';
// Round 5 (web): typed phone commands go to the Android app, a typed WhatsApp with a time is not sent now,
// voice mode stops after repeated network errors, and AI/backend errors are plain English.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const R = require('../frontend/command-router.js');

// 1. Typed phone commands: only short phone-action texts reach JarvisNative.runCommand.
for (const t of ['call amma', 'Hey Jarvis call amma', 'dial 9876543210', 'open camera', 'launch spotify', 'battery',
  'what is my battery level', 'turn on the torch', 'flashlight off', 'set an alarm for 7', 'start a timer for 5 minutes', 'volume up'])
  assert.equal(R.looksLikePhoneAction(t), true, t);
for (const t of ['how do I call a function in python', 'why is my battery draining', 'what is a timer', 'open whatsapp',
  'tell me a story about a phone call', 'send whatsapp to ravi saying call me', '', 'please explain how volume of a cone works',
  'call '.repeat(12)])
  assert.equal(R.looksLikePhoneAction(t), false, t);
// Round 5 review: chat about calls never reaches the phone; real calls still do.
for (const t of ['Call of Duty tips', 'call stack overflow', 'ring a bell', 'call center jobs near me', 'dial tips for beginners'])
  assert.equal(R.looksLikePhoneAction(t), false, t);
for (const t of ['call amma', 'dial ravi', 'call 9876543210', 'ring amma', 'call ravi kumar'])
  assert.equal(R.looksLikePhoneAction(t), true, t);

const calls = [];
const bridge = (answer) => ({ runCommand(text) { calls.push(text); if (answer instanceof Error) throw answer; return answer; } });
assert.equal(R.tryNativeCommand('call amma', bridge('{"handled":true,"say":"Calling Amma."}')), 'Calling Amma.');
assert.deepEqual(calls, ['call amma']);
assert.equal(R.tryNativeCommand(' volume up ', bridge('{"handled":true}')), 'Done.', 'handled with no words still answers');
assert.equal(R.tryNativeCommand('open camera', bridge('{"handled":false}')), '', 'not handled: the page carries on');
assert.equal(R.tryNativeCommand('open camera', bridge('not json')), '', 'bad JSON: the page carries on');
assert.equal(R.tryNativeCommand('open camera', bridge(new Error('bridge gone'))), '', 'a throwing bridge: the page carries on');
assert.equal(R.tryNativeCommand('open camera', bridge(null)), '');
calls.length = 0;
assert.equal(R.tryNativeCommand('tell me a joke', bridge('{"handled":true,"say":"x"}')), '');
assert.equal(R.tryNativeCommand('call amma', bridge('{"handled":true,"say":"x"}'), true), '', 'a message with a file goes to the AI');
assert.deepEqual(calls, [], 'ordinary chat and file messages never reach the bridge');
assert.equal(R.tryNativeCommand('call amma', {}), '', 'an older app without runCommand');
assert.equal(R.tryNativeCommand('call amma', undefined), '', 'the website');

// 2. Typed WhatsApp with a time: the time leaves the name and the message is marked scheduled.
const send = (t) => R.parseWhatsAppSend(t);
assert.deepEqual(send('whatsapp to ravi at 5:30 saying hi'), [{ to: 'ravi', message: 'hi', scheduled: 'at 5:30' }]);
assert.deepEqual(send('send whatsapp to ravi at 5:30 pm saying hi'), [{ to: 'ravi', message: 'hi', scheduled: 'at 5:30 pm' }]);
assert.deepEqual(send('whatsapp ravi at 5 saying hi'), [{ to: 'ravi', message: 'hi', scheduled: 'at 5' }]);
assert.deepEqual(send('send whatsapp to ravi kumar in 10 minutes saying call me'), [{ to: 'ravi kumar', message: 'call me', scheduled: 'in 10 minutes' }]);
assert.deepEqual(send('message ravi on whatsapp tonight saying hi'), [{ to: 'ravi', message: 'hi', scheduled: 'tonight' }]);
assert.deepEqual(send('send a whatsapp message to amma at 7 am: wake up'), [{ to: 'amma', message: 'wake up', scheduled: 'at 7 am' }]);
assert.deepEqual(send('send whatsapp to ravi at 5:30'), [{ to: 'ravi', message: '', scheduled: 'at 5:30' }], '"5:30" is not "who: what"');
// A time inside the message itself is just words.
assert.deepEqual(send('send whatsapp to ravi saying meet at 5:30'), [{ to: 'ravi', message: 'meet at 5:30' }]);
assert.deepEqual(send('send whatsapp to ravi saying see you tomorrow'), [{ to: 'ravi', message: 'see you tomorrow' }]);
assert.equal(R.scheduleHint({ to: 'Ravi', message: 'hi', scheduled: 'at 5:30' }, true),
  "To schedule a message, say it to Jarvis by voice, e.g. 'Hey Jarvis, at 5:30 send hi to Ravi'. Nothing was sent.");
assert.match(R.scheduleHint({ to: 'ravi', message: '', scheduled: 'tonight' }, false), /'Hey Jarvis, tonight send hi to ravi'.*Android app.*Nothing was sent\.$/);

const script = fs.readFileSync(path.join(__dirname, '..', 'frontend', 'script.js'), 'utf8');
assert.match(script, /if \(draft\[0\]\.scheduled\) showMessage\("J\.A\.R\.V\.I\.S", window\.KalkiRouter\.scheduleHint\(/,
  'a scheduled draft is answered before anything opens WhatsApp');
assert.match(script, /tryNativeCommand\(userText, window\.JarvisNative, Boolean\(window\.kalkiPendingFile\)\) \|\| nativeOfflineAnswer\(userText\)/,
  'typed phone actions go to the app before the AI');

// 3. Voice mode: two network (or busy) errors in a row stop it; anything else keeps listening.
assert.equal(R.voiceStopMessage('network', 1), '');
assert.equal(R.voiceStopMessage('network', 2), 'No internet: voice needs a connection.');
assert.match(R.voiceStopMessage('busy', 2), /busy/);
assert.equal(R.voiceStopMessage('no-speech', 5), '');
assert.equal(R.voiceErrorKind('aborted'), '');
assert.match(script, /voiceNetErrors = window\.KalkiRouter\.voiceErrorKind\(code\) \? voiceNetErrors \+ 1 : 0/);
assert.match(script, /voiceTurnPending = true; voiceNetErrors = 0;/, 'a heard result resets the count');

// 4. AI errors: a network failure or being offline reads as offline; other messages are kept.
const online = { navigator: { onLine: true } };
assert.equal(R.aiErrorText(new TypeError('Failed to fetch'), online), R.OFFLINE);
assert.equal(R.aiErrorText(new TypeError('Load failed'), online), R.OFFLINE);
assert.equal(R.aiErrorText(new Error('Claude key was refused.'), { navigator: { onLine: false } }), R.OFFLINE);
assert.equal(R.aiErrorText(new Error('Claude key was refused.'), online), 'Claude key was refused.');
assert.equal(R.aiErrorText(null, online), 'The AI reply failed. Please try again.');

// 5. Backend errors: the server's own JSON message when it answered; "waking up" only when it did not.
const err = (message, extra) => Object.assign(new Error(message), extra);
assert.equal(R.backendErrorText(err('Too many requests. Try again in a minute.', { status: 429, fromServer: true }), undefined, online),
  'Too many requests. Try again in a minute.');
assert.match(R.backendErrorText(new TypeError('Failed to fetch'), undefined, online), /waking up.*Nothing was executed\.$/);
assert.match(R.backendErrorText(err('The operation was aborted.', { name: 'AbortError' }), 'Nothing was sent.', online), /waking up.*Nothing was sent\.$/);
assert.match(R.backendErrorText(err('Backend command bridge unavailable.', { status: 503, fromServer: false }), undefined, online), /waking up/);
assert.match(R.backendErrorText(err('Backend command bridge unavailable.', { status: 500, fromServer: false }), undefined, online), /error 500/);
assert.match(R.backendErrorText(new TypeError('Failed to fetch'), undefined, { navigator: { onLine: false } }), /^You’re offline/);
assert.doesNotMatch(script, /kalkiBackendReached/);
console.log('round 5 web fixes ok');
