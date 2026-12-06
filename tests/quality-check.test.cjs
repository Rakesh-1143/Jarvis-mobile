'use strict';
const assert = require('assert');
const { checkText, checkRepo, MAX_LINES, CEILINGS } = require('../scripts/quality-check.cjs');

// Empty catch blocks fail; logged or commented ones pass. (Built from parts so this file does not trip the gate.)
const C = 'catch';
assert.strictEqual(checkText('backend/a.js', `try { x(); } ${C} (e) {}\n`).length, 1);
assert.strictEqual(checkText('backend/a.js', `try { x(); } ${C} {\n\n}\n`).length, 1);
assert.strictEqual(checkText('android/app/src/main/A.java', `try { x(); } ${C} (Exception e) {\n    }\n`).length, 1);
assert.deepStrictEqual(checkText('backend/a.js', 'try { x(); } catch (_) { /* storage blocked */ }\n'), []);
assert.deepStrictEqual(checkText('android/app/src/main/A.java', 'try { x(); } catch (Exception e) { ErrorLog.ignored("A.x", e); }\n'), []);
assert.strictEqual(checkText('desktop-agent/a.py', 'try:\n    x()\nexcept Exception:\n    pass\n').length, 1);

// Error logs must name the method they came from.
assert.strictEqual(checkText('android/app/src/main/A.java', 'ErrorLog.ignored("Extras.try", ex);\n').length, 1);
assert.deepStrictEqual(checkText('android/app/src/main/A.java', 'ErrorLog.ignored("Extras.calls", ex);\n'), []);

// Long files fail; the two older files have a fixed ceiling.
const long = 'x\n'.repeat(MAX_LINES + 1);
assert.match(checkText('backend/big.js', long)[0], /1001 lines, the limit is 1000/);
assert.deepStrictEqual(checkText('backend/ok.js', 'x\n'.repeat(MAX_LINES)), []);
for (const [file, max] of Object.entries(CEILINGS)) {
  assert.deepStrictEqual(checkText(file, 'x\n'.repeat(max)), []);
  assert.strictEqual(checkText(file, 'x\n'.repeat(max + 1)).length, 1);
}

// Keys and wildcard CORS fail in app code, but test fixtures may contain fake ones.
const fakeKey = 'AIza' + 'A'.repeat(35);
assert.strictEqual(checkText('frontend/a.js', `const k = "${fakeKey}";\n`).length, 1);
assert.deepStrictEqual(checkText('tests/a.test.cjs', `const k = "${fakeKey}";\n`), []);
assert.strictEqual(checkText('backend/server.js', "res.setHeader('Access-Control-Allow-Origin', '*');\n").length, 1);
assert.strictEqual(checkText('backend/server.js', "headers: { 'Access-Control-Allow-Origin': '*' }\n").length, 1);
assert.deepStrictEqual(checkText('backend/server.js', "res.setHeader('Access-Control-Allow-Origin', origin);\n"), []);

// The repository itself passes.
const repo = checkRepo();
assert.ok(repo.files > 50, `expected to scan the source tree, scanned ${repo.files}`);
assert.deepStrictEqual(repo.problems, []);

console.log('quality-check tests passed');
