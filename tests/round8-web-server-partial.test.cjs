// Round 8 (cut short at the user's request): Hindi/Telugu time and weather, rupee questions,
// Telegram/Notion questions left to the AI, Notion "add X to notion", and the native reply listener.
const assert = require('assert');
const path = require('path');
const fs = require('fs');
const router = require(path.join(__dirname, '../frontend/command-router.js'));
const tools = require(path.join(__dirname, '../backend/everyday-tools.js'));
const pc = require(path.join(__dirname, '../backend/personal-connectors.js'));

for (const t of ['time enta', 'ippudu time entha', 'abhi kitne baje hai', 'ఇప్పుడు టైం ఎంత']) {
  assert.strictEqual(router.detectEverydayTool(t), 'time', `router time: ${t}`);
}
for (const t of ['aaj ka mausam', 'mausam kaisa hai', 'vathavaranam ela undi']) {
  assert.strictEqual(router.detectEverydayTool(t), 'weather', `router weather: ${t}`);
}
assert.notStrictEqual(router.detectEverydayTool('how much time does it take to boil an egg'), 'time');
assert.match(router.normalizeCommand('100 dollar kitne rupaye'), /100 dollar to rupees/);

// The two copies of the rules must stay the same.
const src = (f) => fs.readFileSync(path.join(__dirname, '..', f), 'utf8');
const rule = (s, name) => (s.match(new RegExp(`\\[["']${name}["'],\\s*(\\/.*\\/i)\\]`)) || [])[1];
for (const name of ['time', 'weather']) {
  assert.ok(rule(src('frontend/command-router.js'), name), `router has ${name}`);
  assert.strictEqual(rule(src('frontend/command-router.js'), name), rule(src('backend/everyday-tools.js'), name), `${name} rules match`);
}

const detect = pc.detect || (pc._test && pc._test.detect);
if (detect) {
  assert.strictEqual(detect('how do I use telegram to share files'), null);
  assert.strictEqual(detect('is notion free'), null);
}
const parseNote = pc.parseNote || (pc._test && pc._test.parseNote);
if (parseNote) assert.strictEqual(parseNote('add buy milk to notion').content, 'buy milk');

const extras = src('frontend/kalki-extras.js');
assert.ok(extras.includes('"kalki-native-reply"') && extras.includes('.slice(0, 500)'));
console.log('round8 partial tests passed');
