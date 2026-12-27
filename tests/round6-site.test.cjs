'use strict';
// Round 6 (website): every page has a description, Open Graph tags, a favicon, a skip link and a focus style; Beta and
// Docs stay reachable at tablet widths; the beta, privacy, support, terms, docs and Android pages describe the app as
// it is; and every inline script still parses.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const ROOT = path.join(__dirname, '..');
const read = (f) => fs.readFileSync(path.join(ROOT, f), 'utf8');

const PAGES = ['about.html', 'android.html', 'beta.html', 'docs.html', 'features.html', 'help.html', 'pricing.html', 'privacy.html',
  'refunds.html', 'roadmap.html', 'security.html', 'support.html', 'terms.html'];
for (const f of PAGES) {
  const s = read(f);
  assert.match(s, /<meta name="description" content="[^"]{20,}">/, `${f}: description`);
  assert.match(s, /<meta property="og:title" content="[^"]+">/, `${f}: og:title`);
  assert.match(s, /<meta property="og:description" content="[^"]{20,}">/, `${f}: og:description`);
  assert.match(s, /<link rel="icon" href="data:image\/svg\+xml,/, `${f}: favicon`);
  assert.match(s, /<body[^>]*><a class="skip" href="#main">Skip to main content<\/a>/, `${f}: skip link first`);
  assert.equal((s.match(/<main[^>]*\bid="main"/g) || []).length, 1, `${f}: one main#main`);
  // Pages without site.css carry the skip and focus styles inline.
  if (s.includes('site.css')) assert.match(s, /href="site\.css\?v=2"/, `${f}: new site.css tag`);
  else assert.match(s, /\.skip\{[^}]*left:-999px[^}]*\}\.skip:focus\{left:12px\}:focus-visible\{/, `${f}: inline skip/focus styles`);
  // Inline scripts parse.
  for (const m of s.matchAll(/<script(?![^>]*\bsrc=)[^>]*>([\s\S]*?)<\/script>/g)) new vm.Script(m[1], { filename: f });
}
for (const f of ['frontend/index.html', 'frontend/settings.html', 'frontend/connectors.html'])
  for (const m of read(f).matchAll(/<script(?![^>]*\bsrc=)[^>]*>([\s\S]*?)<\/script>/g)) new vm.Script(m[1], { filename: f });

// Beta and Docs: no longer hidden between 681 and 920 px; the menu button shows up to 920 px instead.
const css = read('site.css');
assert.doesNotMatch(css, /nth-child\(4\)[^{]*\{display:none/, 'Beta and Docs are not hidden');
const mid = css.slice(css.indexOf('@media(max-width:920px)'), css.indexOf('@media(max-width:680px)'));
assert.match(mid, /\.nav-toggle\{display:block\}/, 'menu button from 920 px');
assert.match(mid, /\.nav-links\{display:none;position:absolute;top:100%/, 'links move into the menu');
assert.match(mid, /\.nav-links\.open\{display:flex\}/, 'the menu opens (site.js toggles .open)');
assert.match(read('site.js'), /links\.classList\.toggle\('open', open\)/);
assert.match(css, /:focus-visible\{outline:2px solid var\(--mint\)/);

// Statements that were no longer true.
const beta = read('beta.html');
assert.doesNotMatch(beta, /does not auto-reply, send messages, schedule tasks, or run background jobs/);
assert.doesNotMatch(beta, /nothing sends, schedules, or replies in the background/);
assert.doesNotMatch(beta, /to turn on your beta access/);
assert.match(beta, /never auto-replies/);
assert.match(beta, /records your email as approved/);
const privacy = read('privacy.html');
assert.match(privacy, /Last updated: December 2026/);
for (const word of ['Hey Jarvis', 'Live translator', 'Live typing', 'Camera:', 'Contacts', 'Call log', 'Calendar', 'Notification access', 'Accessibility', 'Voice ID', 'Record my voice',
  'Google tokens', 'Telegram', 'Beta access', 'Disconnect', 'Clear local personal data'])
  assert.ok(privacy.includes(word), `privacy mentions ${word}`);
assert.match(read('support.html'), /Disconnect a service yourself/);
assert.doesNotMatch(read('terms.html'), /send messages in the background/);
const docs = read('docs.html');
for (const id of ['android-setup', 'desktop-companion']) assert.match(docs, new RegExp(`id="${id}"`));
for (const word of ['default assistant', 'alarms and reminders', 'Unrestricted', 'notification access', 'fast listening', 'Pair this desktop'])
  assert.ok(docs.toLowerCase().includes(word.toLowerCase()), `docs mention ${word}`);
assert.doesNotMatch(read('android.html'), /Wake-word behavior is under testing/);
console.log('round6-site: ok');
