'use strict';
// Every page that takes or shares storage with a key has a Content-Security-Policy: text that sneaks into a page can't run as
// a script, and a script can't send a saved key to an address the page doesn't use. No network.
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');

const read = (f) => fs.readFileSync(path.join(__dirname, '..', f), 'utf8').replace(/\r\n/g, '\n');
const BACKEND = 'https://jarvis-backend-s5xl.onrender.com';
const rules = (policy) => Object.fromEntries(policy.split(';').map((part) => part.trim().split(/\s+/)).map(([name, ...values]) => [name, values]));
const strict = (page, r) => {
  assert.deepEqual(r['default-src'], ["'self'"], page);
  for (const name of ['object-src', 'frame-src', 'base-uri', 'form-action']) assert.deepEqual(r[name], ["'none'"], `${page}: ${name}`);
  assert.ok(r['script-src'].every((v) => v === "'self'" || /^'sha256-[\w+/]+=*'$/.test(v)), `${page}: only its own files and the listed inline scripts may run`);
};

// Pages with the policy in their HTML: the addresses each one talks to, and nothing more.
const PAGES = {
  'frontend/index.html': ["'self'", BACKEND, 'https://generativelanguage.googleapis.com', 'https://api.anthropic.com', 'https://openrouter.ai', 'http://127.0.0.1:43187'],
  'frontend/settings.html': ["'none'"],
  'beta.html': [BACKEND]
};
for (const [page, connect] of Object.entries(PAGES)) {
  const html = read(page), tag = /<meta http-equiv="Content-Security-Policy" content="([^"]+)">/.exec(html);
  assert.ok(tag, `${page} has a policy`);
  assert.ok(tag.index < html.search(/<(script|link|style)\b/), `${page}: the policy comes before everything it covers`);
  const r = rules(tag[1]);
  strict(page, r);
  assert.deepEqual(r['connect-src'], connect, `${page}: connect-src`);
  const used = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)].map((m) => `'sha256-${crypto.createHash('sha256').update(m[1]).digest('base64')}'`);
  assert.deepEqual(r['script-src'], ["'self'", ...used], `${page}: an inline script changed, so it would not run. Put these in script-src: ${used.join(' ')}`);
  assert.doesNotMatch(html, /<[^>]+\son[a-z]+\s*=/i, `${page}: a handler like onclick="..." would not run; use addEventListener`);
}

// Two pages have no script in their HTML; their first script sets the policy before it does anything else.
for (const [page, script] of [['frontend/connectors.html', 'frontend/connectors.js'], ['frontend/admin.html', 'frontend/admin.js']]) {
  assert.doesNotMatch(read(page), /<script>|<[^>]+\son[a-z]+\s*=/i, `${page} has no script in its HTML`);
  const added = [], stop = new Error('policy set');
  const document = { getElementById: () => ({}), createElement: (name) => ({ name }), head: { append(tag) { added.push(tag); throw stop; } } };
  assert.throws(() => new Function('document', 'window', 'localStorage', 'fetch', read(script))(document, {}, {}, () => assert.fail('asked the server first')), stop);
  assert.equal(added[0].name, 'meta');
  assert.equal(added[0].httpEquiv, 'Content-Security-Policy');
  strict(page, rules(added[0].content));
  assert.deepEqual(rules(added[0].content)['connect-src'], [BACKEND], page);
}

// Handlers written inside HTML strings would not run either, and a new address must be added to the policy above.
const known = new Set([BACKEND, ...PAGES['frontend/index.html'], 'https://open.spotify.com', 'https://www.google.com', 'https://wa.me']); // the last three are only opened as pages
for (const file of fs.readdirSync(path.join(__dirname, '..', 'frontend')).filter((f) => f.endsWith('.js'))) {
  const source = read(`frontend/${file}`);
  assert.doesNotMatch(source, /<[a-z][^>`'"]*\son[a-z]+=/i, `${file}: a handler inside an HTML string would not run`);
  for (const [address] of source.matchAll(/(?:https?|wss?):\/\/[\w.-]+(?::\d+)?/g)) assert.ok(known.has(address), `${file} uses ${address}: add it to connect-src if the page sends requests there`);
}
console.log('page protection tests passed');
