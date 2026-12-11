'use strict';
// Review fixes (web and server): weather places leave out times of day and weeks and keep non-English letters;
// WhatsApp drafts don't take a question as a contact's name, and "send whatsapp to ravi" asks what to say.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const W = require('../backend/weather-tool.js');
const R = require('../frontend/command-router.js');

// Weather: when-words are not places.
for (const [said, place] of [
  ['weather at night', ''], ['is it going to rain in the afternoon', ''], ['rain in the afternoon', ''],
  ['weather for next week in pune', 'pune'], ['weather for the weekend', ''], ['weather this week', ''],
  ['how hot will it be tomorrow afternoon', ''], ['weather tomorrow morning', ''], ['will it rain this evening', ''],
  ['weather in São Paulo', 'São Paulo'], ['weather in Zürich tonight', 'Zürich'], ['weather in new york city at night', 'new york city'],
  ['weather for the next 3 days in delhi', 'delhi'], ['weather now in mumbai please', 'mumbai'],
  // Unchanged
  ['weather in Delhi tomorrow', 'Delhi'], ['weather for tomorrow in new york?', 'new york'], ['weather at the moment', ''], ['weather', '']
]) assert.equal(W.weatherPlace(said), place, said);

// WhatsApp: the loose "name saying words" form needs a real name (a number, or two words at most, no question words).
for (const t of ['is whatsapp working that is weird', 'why is whatsapp slow that is strange', 'whatsapp can you check that it works', 'what is whatsapp'])
  assert.equal(R.parseWhatsAppSend(t), null, t);
assert.deepEqual(R.parseWhatsAppSend('whatsapp ravi saying hello'), [{ to: 'ravi', message: 'hello' }]);
assert.deepEqual(R.parseWhatsAppSend('whatsapp ravi kumar saying hi'), [{ to: 'ravi kumar', message: 'hi' }]);
assert.deepEqual(R.parseWhatsAppSend('whatsapp +91 98765 43210 saying hi'), [{ to: '+91 98765 43210', message: 'hi' }]);
assert.equal(R.parseWhatsAppSend('whatsapp ravi kumar sharma saying hi'), null, 'three words is not a name');
assert.deepEqual(R.parseWhatsAppSend('whatsapp mom: i am home'), [{ to: 'mom', message: 'i am home' }]);

// Who but not what: the contact with an empty message, and the page asks what to say instead of opening anything.
assert.deepEqual(R.parseWhatsAppSend('send whatsapp to 9876543210'), [{ to: '9876543210', message: '' }]);
assert.deepEqual(R.parseWhatsAppSend('send whatsapp to +91 98765 43210'), [{ to: '+91 98765 43210', message: '' }]);
assert.deepEqual(R.parseWhatsAppSend('send whatsapp to ravi'), [{ to: 'ravi', message: '' }]);
assert.deepEqual(R.parseWhatsAppSend('send whatsapp to 9876543210 saying hi'), [{ to: '9876543210', message: 'hi' }]);
assert.deepEqual(R.parseWhatsAppSend('send whatsapp to ravi call me')[0], { to: 'ravi', message: 'call me' });
assert.match(R.askWhatToSay('ravi'), /^What should I say to ravi\? .*Nothing was sent\.$/);
const script = fs.readFileSync(path.join(__dirname, '..', 'frontend', 'script.js'), 'utf8');
assert.match(script, /if \(draft\[0\]\.message\) sendWhatsAppDraft\(draft\); else showMessage\("J\.A\.R\.V\.I\.S", window\.KalkiRouter\.askWhatToSay\(draft\[0\]\.to\)/,
  'an empty message asks instead of opening WhatsApp');
assert.ok(script.split('\n').length <= 922, 'script.js did not grow');
console.log('review fixes ok');
