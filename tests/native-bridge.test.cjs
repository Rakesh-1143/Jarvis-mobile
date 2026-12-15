'use strict';
// The page and the Android app agree on the native bridges: every window.JarvisNative / window.JarvisAutomation method
// the page (frontend/ and the root pages) calls is an @JavascriptInterface method of the Java class registered under that
// name, every bridge the page uses is registered, and no registered bridge or bridge method is left that the page never
// calls (dead bridge code that page script could still reach). Reads files only.
const assert = require('node:assert/strict');
const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const JAVA = path.join(ROOT, 'android/app/src/main/java/com/growthos/jarvis');
// Bridge name → the Java file whose @JavascriptInterface methods it exposes.
const BRIDGES = { JarvisNative: 'MainActivity.java', JarvisAutomation: 'AutomationBridge.java' };
// Exposed on purpose though the page does not call them yet (a read with no side effects).
const UNUSED_OK = { JarvisAutomation: ['exactAlarmsAllowed'] };

function pageFiles() {
  const out = [];
  const walk = (dir) => {
    for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
      if (e.name === 'node_modules' || e.name === 'vendor') continue;
      const p = path.join(dir, e.name);
      if (e.isDirectory()) walk(p);
      else if (/\.(?:js|html|mjs)$/.test(e.name)) out.push(p);
    }
  };
  walk(path.join(ROOT, 'frontend'));
  for (const f of fs.readdirSync(ROOT)) if (/\.(?:js|html)$/.test(f)) out.push(path.join(ROOT, f));
  return out;
}

/** The methods of each bridge one page file calls or checks for, with simple aliases (bridge = window.JarvisNative). */
function calledIn(text) {
  const found = {};
  for (const name of Object.keys(BRIDGES).concat(['JarvisAdvanced'])) {
    const names = new Set();
    const values = [name];
    // const native = () => window.JarvisAutomation || null;  …  const n = native();
    for (const m of text.matchAll(new RegExp(`\\b(\\w+)\\s*=\\s*\\(\\)\\s*=>\\s*(?:window\\.)?${name}\\b`, 'g'))) {
      values.push(`${m[1]}()`);
      for (const a of text.matchAll(new RegExp(`\\b(?:const|let|var)\\s+(\\w+)\\s*=\\s*${m[1]}\\(\\)`, 'g'))) values.push(a[1]);
    }
    // const bridge = window.JarvisNative;
    for (const m of text.matchAll(new RegExp(`\\b(\\w+)\\s*=\\s*window\\.${name}\\b(?!\\s*\\??\\.)`, 'g'))) values.push(m[1]);
    for (const v of values) {
      const esc = v.replace(/[()]/g, '\\$&');
      for (const m of text.matchAll(new RegExp(`(?<![\\w.])(?:window\\.)?${esc}\\??\\.(\\w+)`, 'g'))) names.add(m[1]);
    }
    if (names.size || new RegExp(`window\\.${name}\\b`).test(text)) found[name] = names;
  }
  return found;
}

function exposed(file) {
  const text = fs.readFileSync(path.join(JAVA, file), 'utf8');
  return new Set([...text.matchAll(/@JavascriptInterface\s+public\s+[\w<>[\]]+\s+(\w+)\s*\(/g)].map((m) => m[1]));
}

const used = {};
for (const f of pageFiles()) {
  const rel = path.relative(ROOT, f);
  for (const [bridge, names] of Object.entries(calledIn(fs.readFileSync(f, 'utf8')))) {
    used[bridge] = used[bridge] || new Map();
    for (const n of names) if (!used[bridge].has(n)) used[bridge].set(n, rel);
  }
}

// 1. Every bridge the page reaches for is registered by MainActivity, and every registered bridge is used by the page.
const main = fs.readFileSync(path.join(JAVA, 'MainActivity.java'), 'utf8');
const registered = [...main.matchAll(/addJavascriptInterface\(.*?,\s*"(\w+)"\)/g)].map((m) => m[1]).sort();
assert.deepEqual(registered, Object.keys(BRIDGES).sort(), 'MainActivity registers exactly the bridges this test knows');
for (const bridge of Object.keys(used)) assert.ok(BRIDGES[bridge], `the page uses window.${bridge}, which the app does not register`);
for (const bridge of registered) assert.ok(used[bridge] && used[bridge].size, `window.${bridge} is registered but the page never calls it`);

// 2. Every method the page calls exists in the Java bridge; every exposed method is called (or listed as kept on purpose).
for (const [bridge, file] of Object.entries(BRIDGES)) {
  const have = exposed(file);
  assert.ok(have.size > 0, `${file} exposes @JavascriptInterface methods`);
  for (const [name, where] of used[bridge] || []) {
    assert.ok(have.has(name), `${where} calls ${bridge}.${name}, which ${file} does not expose`);
  }
  const keep = new Set(UNUSED_OK[bridge] || []);
  for (const name of have) {
    assert.ok((used[bridge] && used[bridge].has(name)) || keep.has(name), `${bridge}.${name} (${file}) is never called by the page: remove it`);
  }
}

// 3. The checker itself sees the page's real calls (so a broken pattern can't pass by finding nothing).
for (const name of ['speak', 'startListening', 'enableWakeWord', 'openAssistantSetup', 'offlineAnswer']) assert.ok(used.JarvisNative.has(name), name);
for (const name of ['addReminder', 'listReminders', 'setAlarm', 'openExactAlarmSettings']) assert.ok(used.JarvisAutomation.has(name), name);
const probe = calledIn('const b = window.JarvisNative; b.foo(); window.JarvisNative?.bar(); const nat = () => window.JarvisAutomation || null; const n = nat(); n.baz(); nat().qux();');
assert.deepEqual([...probe.JarvisNative].sort(), ['bar', 'foo']);
assert.deepEqual([...probe.JarvisAutomation].sort(), ['baz', 'qux']);

console.log('native bridge test passed');
