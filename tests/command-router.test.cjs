'use strict';
// How the web app reads commands (frontend/command-router.js). Pure functions: no page, no network.
const assert = require('node:assert/strict');
const R = require('../frontend/command-router.js');

// WhatsApp phrasing: every way people say it opens the right chat with the right words (the person taps Send).
const send = (said) => R.parseWhatsAppSend(said);
assert.deepEqual(send('send whatsapp to Ravi saying hello'), [{ to: 'Ravi', message: 'hello' }]);
assert.deepEqual(send('Jarvis, message Amma on WhatsApp saying I am coming'), [{ to: 'Amma', message: 'I am coming' }]);
assert.deepEqual(send('send good morning to Ravi on whatsapp'), [{ to: 'Ravi', message: 'good morning' }]);
assert.deepEqual(send('open whatsapp and send hello ravi')[0], { to: 'ravi', message: 'hello' });
assert.deepEqual(send('open whatsapp and tell ravi I will be late')[0], { to: 'ravi', message: 'I will be late' });
assert.deepEqual(send('whatsapp send 98765 43210 call me'), [{ to: '98765 43210', message: 'call me' }]);
assert.equal(send('send an email to Ravi'), null, 'not WhatsApp');
assert.equal(send('open whatsapp'), null, 'nothing to send');
assert.equal(send('whatsapp send hi'), null, 'no recipient');
// Round 4: separators after the name, "on whatsapp" in the middle, and a colon.
assert.deepEqual(send('whatsapp ravi saying hello'), [{ to: 'ravi', message: 'hello' }]);
assert.deepEqual(send("tell ravi on whatsapp that I'm late"), [{ to: 'ravi', message: "I'm late" }]);
assert.deepEqual(send('send a whatsapp to ravi: running late'), [{ to: 'ravi', message: 'running late' }]);
assert.deepEqual(send('send WhatsApp to 9876543210 saying I am on the way'), [{ to: '9876543210', message: 'I am on the way' }]);
assert.deepEqual(send('send a whatsapp to ravi saying hello'), [{ to: 'ravi', message: 'hello' }]);
assert.deepEqual(send('whatsapp ravi kumar: see you'), [{ to: 'ravi kumar', message: 'see you' }]);
assert.deepEqual(send('send hello on whatsapp to ravi'), [{ to: 'ravi', message: 'hello' }], 'one candidate, no duplicate');
assert.deepEqual(send('send whatsapp to thatcher saying hi'), [{ to: 'thatcher', message: 'hi' }], '"that" inside a name is not a separator');
assert.equal(send('whatsapp ravi hello'), null, 'no separator and no verb: ask who and what');

// Everyday tools and skills.
assert.equal(R.detectEverydayTool('roll a dice'), 'dice');
assert.equal(R.detectEverydayTool('what time is it'), 'time');
assert.equal(R.detectEverydayTool('convert 10 dollars to rupees'), 'currency');
assert.equal(R.detectEverydayTool('open youtube'), 'openYouTube');
assert.equal(R.detectEverydayTool('play a song on youtube'), 'youtubeSearch');
assert.equal(R.detectEverydayTool('hello there'), null);
assert.equal(R.detectSkill('schedule a meeting tomorrow'), 'calendar');
assert.equal(R.detectSkill('good night'), null);

// Telugu-English normalising and explicit requests.
assert.equal(R.normalizeCommand('youtube teruvu'), 'youtube open');
assert.equal(R.normalizeCommand('  ravi ki message pampu  '), 'ravi ki message send');
assert.equal(R.isExplicitAction('open the camera'), true);
assert.equal(R.isExplicitAction('నాకు చెప్పు'), true);
assert.equal(R.isExplicitAction('nice weather today'), false);
assert.equal(R.isExplicitToolRequest('weather in Hyderabad', 'weather'), true, 'short lookups are clear');
assert.equal(R.isExplicitToolRequest('I was thinking about how the dice landed yesterday at the party', 'dice'), true, '"how" counts as a request');
assert.equal(R.isExplicitToolRequest('my friend has a lucky dice at home with him', 'dice'), false);

// "Kalki, stop please" -> "stop".
assert.equal(R.normalizeVoiceStopPhrase('Kalki, stop please!'), 'stop');
assert.equal(R.normalizeVoiceStopPhrase('  STOP   now '), 'stop');
assert.equal(R.normalizeVoiceStopPhrase(null), '');
console.log('Command router tests passed.');

// The web app and the backend pick the same everyday tool (two copies of the same rules must not drift apart).
const backendTools = require('../backend/everyday-tools.js');
for (const said of ['what time is it', 'weather in hyderabad', 'set a timer', 'roll a dice', 'flip a coin', 'tell me a joke',
  'motivate me', 'ai news', 'translate thank you to telugu', 'convert 10 dollars to rupees', 'meaning of serendipity',
  'generate a password', 'wikipedia charminar', 'open youtube', 'open google', 'play believer on youtube',
  'youtube song kesariya', 'bitcoin price', 'hello there', 'samayam enta']) {
  assert.equal(R.detectEverydayTool(said), backendTools.detectEverydayTool(said), `web and backend disagree on "${said}"`);
}
console.log('Web and backend tool detection match.');

// A timer with a length is a clear request on its own ("set a timer for 5 minutes").
assert.equal(R.isExplicitToolRequest('set a timer for 5 minutes', 'timer'), true);
assert.equal(R.isExplicitToolRequest('timer for 2 minutes', 'timer'), true);
assert.equal(R.isExplicitToolRequest('my old alarm clock is broken', 'timer'), false);
// "message" or "reply" inside an ordinary sentence still reads as WhatsApp only as a whole word.
assert.equal(R.detectSkill('summarize the main message of the gita'), 'whatsapp');
assert.equal(R.detectSkill('messages are nice'), null, 'the word must match whole');
console.log('Timer and WhatsApp keyword tests passed.');

// "Clear history" typed on the page clears this chat; another app's or person's history doesn't.
for (const said of ['clear history', 'Clear chat.', 'can you clear my chat history?', 'Hey Jarvis, clear the chat', 'please delete my conversation', 'delete all my chats', 'I want to clear history',
  'history clear karo', 'meri chat history delete kar do', 'naa chat history delete cheyyi', 'हिस्ट्री क्लियर करो', 'मेरी चैट डिलीट कर दो', 'హిస్టరీ క్లియర్ చెయ్యి', 'నా చాట్ హిస్టరీ క్లియర్ చెయ్యి'])
  assert.equal(R.asksToClear(said), true, said);
for (const said of ['clear my browser history', 'clear youtube history', 'how do I clear history in chrome', 'delete the chat with ravi', 'clear my schedule', 'tell me about indian history', "don't clear history",
  'history homework delete', 'चैट डिलीट मत करो', 'చాట్ డిలీట్ చెయ్యకు', '', null])
  assert.equal(R.asksToClear(said), false, String(said));
console.log('Clear chat wording tests passed.');
