'use strict';
// Every phone test class is started by scripts/android-phone-tests.sh, and the two virtual phones on GitHub share them all.
const assert = require('assert');
const fs = require('fs');
const path = require('path');
const root = path.join(__dirname, '..');
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8');

const script = read('scripts/android-phone-tests.sh');
const classes = fs.readdirSync(path.join(root, 'android/app/src/androidTest/java/com/growthos/jarvis'))
  .filter((file) => file.endsWith('OnPhoneTest.java')).map((file) => file.replace('.java', ''));
assert.ok(classes.length > 10, 'the phone tests have moved: update this test');
// run_with_pictures runs a class in the same way and then fetches the pictures it took.
assert.match(script, /^run_with_pictures\(\) \{.*\n  run_tests "\$1"\n/m);
assert.deepStrictEqual(classes.filter((name) => !new RegExp(`^\\s*run_(?:tests|with_pictures) ${name}\\b`, 'm').test(script)), [], 'phone tests that never run: add them to scripts/android-phone-tests.sh');

// Each half that GitHub starts is one the script knows; an unknown name would run everything twice.
const parts = JSON.parse(read('.github/workflows/android-phone-tests.yml').match(/\|\| '(\[.*?\])'\)/)[1]);
assert.deepStrictEqual(parts, ['phone', 'web']);
for (const part of parts) assert.ok(script.includes(`"\${PART:-}" = ${part} ]`), `the script has no part called ${part}`);

console.log('phone test list passed');
