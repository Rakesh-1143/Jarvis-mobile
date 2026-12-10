'use strict';
const assert = require('assert');
const { review, areasOf, MAX_FILE_BYTES, LARGE_PR_LINES } = require('../scripts/pr-summary.cjs');

const file = (path, extra = {}) => ({ path, status: 'M', added: 1, removed: 0, bytes: 10, text: 'ok\n', ...extra });

// A normal PR with code and tests passes with no warnings.
let r = review([file('backend/server.js'), file('tests/server.test.cjs')], 'Fixes login.');
assert.ok(r.ok);
assert.deepStrictEqual(r.warnings, []);
assert.match(r.markdown, /Automatic PR check/);
assert.match(r.markdown, /<!-- jarvis-pr-check -->/);

// Conflict markers fail. (Built from parts so this file does not look like a conflict itself.)
const conflict = 'a\n' + '<'.repeat(7) + ' HEAD\nb\n' + '='.repeat(7) + '\nc\n' + '>'.repeat(7) + ' main\n';
r = review([file('frontend/app.js', { text: conflict })], 'x');
assert.ok(!r.ok);
assert.match(r.failures[0], /conflict markers/);
// A Markdown heading underlined with exactly seven = signs is not a conflict.
assert.ok(review([file('docs/notes.md', { text: 'Lessons\n' + '='.repeat(7) + '\n\nText.\n' })], 'x').ok);
// A line of "=" signs inside a Markdown file alone is fine only when it is not exactly seven.
assert.ok(review([file('README.md', { text: 'Title\n=====\n' })], 'x').ok);

// Secret and signing files fail when added; example env files are fine.
for (const p of ['backend/.env', 'android/jarvis.keystore', 'release.jks', 'android/app/google-services.json', 'service-account-prod.json']) {
  assert.ok(!review([file(p, { status: 'A' })], 'x').ok, p);
}
assert.ok(review([file('backend/.env.example', { status: 'A' })], 'x').ok);

// Big added files fail.
assert.ok(!review([file('voice-training/model.bin', { status: 'A', bytes: MAX_FILE_BYTES + 1, text: null })], 'x').ok);
assert.ok(review([file('voice-training/model.bin', { status: 'A', bytes: MAX_FILE_BYTES, text: null })], 'x').ok);

// Deleted files are never checked.
assert.ok(review([file('backend/.env', { status: 'D', text: conflict })], 'x').ok);

// Warnings: app code without tests, a very large PR, and an empty description.
r = review([file('android/app/src/main/java/A.java', { added: LARGE_PR_LINES + 1 })], '  ');
assert.ok(r.ok);
assert.strictEqual(r.warnings.length, 3);
assert.ok(review([file('android/app/src/main/java/A.java'), file('android/app/src/test/java/ATest.java')], 'x').warnings.length === 0);
assert.strictEqual(review([file('desktop-agent/agent.py')], 'x').warnings.length, 1);
assert.strictEqual(review([file('desktop-agent/agent.py'), file('desktop-agent/tests/test_agent.py')], 'x').warnings.length, 0);

// Areas.
assert.deepStrictEqual(areasOf(['android/x', 'index.html', 'DEPLOYMENT.md', '.github/workflows/a.yml']), ['Android app', 'CI workflows', 'Website', 'Docs']);

console.log('pr-summary tests passed');
