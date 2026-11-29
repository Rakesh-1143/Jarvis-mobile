const assert = require('node:assert/strict');
const P = require('../backend/personal-connectors.js');

// Intent detection: reads never become sends; other commands are untouched.
assert.equal(P.detect('read my telegram messages'), 'telegramRead');
assert.equal(P.detect('check telegram'), 'telegramRead');
assert.equal(P.detect('send telegram to ravi saying hi'), 'telegramSend');
assert.equal(P.detect('create a notion note saying buy milk'), 'notionCreate');
assert.equal(P.detect('read my notion note about groceries'), 'notionRead');
assert.equal(P.detect('search notion for groceries'), 'notionSearch');
assert.equal(P.detect('send whatsapp to ravi saying hi'), null);
assert.equal(P.detect('what time is it'), null);

assert.deepEqual(P.parseSend('send telegram to ravi saying I will be late'), { to: 'ravi', message: 'I will be late' });
assert.deepEqual(P.parseSend('send a telegram message to me saying reached home'), { to: 'me', message: 'reached home' });
assert.deepEqual(P.parseSend('tell amma on telegram that I reached'), { to: 'amma', message: 'I reached' });
assert.deepEqual(P.parseNote('add to notion titled Ideas saying build a bot'), { title: 'Ideas', content: 'build a bot' });
assert.equal(P.parseQuery('show my notion notes'), '');
assert.equal(P.parseQuery('search notion for groceries'), 'groceries');

// Without the personal key nothing runs.
(async () => {
  delete process.env.JARVIS_PERSONAL_KEY;
  assert.match((await P.handle({ text: 'send telegram to ravi saying hi' }, 'x')).message, /JARVIS_PERSONAL_KEY/);
  process.env.JARVIS_PERSONAL_KEY = 'k'.repeat(40);
  assert.equal((await P.handle({ text: 'read my telegram messages' }, 'wrong')).needsPersonalKey, true);
  assert.equal((await P.handle({ confirmId: 'nope', confirm: true }, 'k'.repeat(40))).executed, false);
  console.log('personal connectors tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
