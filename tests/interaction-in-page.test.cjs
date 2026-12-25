'use strict';
// The chat works out "should I ask back first?" and the tone in the page. It used to ask the server, so every AI reply
// waited up to 2.5 seconds for a sleeping server, and the chat was sent there. No network.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const read = (f) => fs.readFileSync(path.join(__dirname, '..', f), 'utf8');
const server = require('../backend/interaction-brain.js');
const source = read('frontend/interaction-brain.js');
assert.equal(source, read('backend/interaction-brain.js'), 'frontend/ and backend/ hold the same interaction-brain.js: change both');

// In a browser there is no module: the same functions come from window.KalkiInteraction, and nothing else becomes global.
const page = { window: {} };
vm.runInNewContext(source, page);
assert.deepEqual(Object.keys(page), ['window'], 'no other global names');
const inPage = page.window.KalkiInteraction;
const plain = (x) => JSON.parse(JSON.stringify(x));
const chat = [{ type: 'user', text: 'hi' }, { type: 'ai', text: 'Hello!' }];
for (const text of ['hi', 'send a message', 'send a message to Ravi saying hello', 'how do I send money abroad?', 'schedule a meeting with Ravi', 'schedule a meeting with Ravi tomorrow at 5',
  'remind me', 'I am so tired today', 'what is my plan for today', 'draft a reply to this email politely', 'అమ్మకి మెసేజ్ పంపు', 'Ravi ko message bhejo', '', 'x'.repeat(5000)]) {
  for (const profile of [{}, { displayName: 'Ali', language: 'telugu', responseStyle: 'detailed' }]) {
    const input = { text, messages: chat, profile, preferences: { askFollowUps: true } };
    assert.deepEqual(plain(inPage.analyze(input)), plain(server.analyze(input)), text.slice(0, 60));
  }
}
assert.equal(inPage.analyze({ text: 'send a message', preferences: { askFollowUps: true } }).clarification.code, 'MISSING_RECIPIENT');
assert.equal(inPage.analyze({ text: 'send a message', preferences: { askFollowUps: false } }).clarification, null, 'follow-up questions can be turned off');

// The page loads it before script.js, and neither the reply nor the greeting asks the server.
const html = read('frontend/index.html'), script = read('frontend/script.js'), extras = read('frontend/kalki-extras.js');
assert.ok(html.indexOf('src="interaction-brain.js') > 0 && html.indexOf('src="interaction-brain.js') < html.indexOf('src="script.js'));
assert.doesNotMatch(script + extras, /api\/interaction/, 'no request to the server before a reply');
assert.match(script, /const interaction = analyzeInteraction\(userText\);/);
console.log('interaction in page tests passed');
