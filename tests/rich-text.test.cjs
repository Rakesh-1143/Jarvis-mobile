'use strict';
// An AI's answer is shown as formatted text (frontend/rich-text.js): bold, lists, tables, links and code instead of ** and #
// signs, also while it is still being written, and never as HTML. A made-up page: no browser, no network.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.join(__dirname, '..');
const read = (f) => fs.readFileSync(path.join(ROOT, f), 'utf8');
const escape = (t) => t.replace(/&/g, '&amp;').replace(/</g, '&lt;');

/** As much of a page as rich-text.js uses. */
function element(tag) {
  const e = { tag, className: '', children: [], listeners: {}, addEventListener: (type, f) => { e.listeners[type] = f; } };
  e.append = (...all) => { e.children.push(...all); };
  e.replaceChildren = (...all) => { e.children = all; };
  Object.defineProperty(e, 'textContent', { get: () => e.children.map((c) => (typeof c === 'string' ? c : c.textContent)).join(''), set: (t) => { e.children = [String(t)]; } });
  return e;
}
const win = {}, copied = [];
new Function('window', 'document', 'navigator', 'setTimeout', read('frontend/rich-text.js'))(win, { createElement: element }, { clipboard: { writeText: async (t) => { copied.push(t); } } }, () => 0);

/** The nodes written out: <tag>…</tag>, with a link's address and a list's first number. */
const out = (n) => (typeof n === 'string' ? escape(n) : `<${n.tag}${n.href ? ` ${n.href}` : ''}${n.start ? ` ${n.start}` : ''}>${n.children.map(out).join('')}</${n.tag}>`);
function shown(text, writing) { const box = element('box'); win.KalkiText.render(box, text, writing); return box.children.map(out).join(''); }
const is = (text, html, why) => assert.equal(shown(text), html, why || text);

// Words
is('Hello Boss', '<p>Hello Boss</p>');
is('one\ntwo\n\nthree', '<p>one<br></br>two</p><p>three</p>', 'its own lines and paragraphs stay');
is('about **12 dosas**, *not* `idli`', '<p>about <strong>12 dosas</strong>, <em>not</em> <code>idli</code></p>');
is('**ధర ₹1,180** మాత్రమే', '<p><strong>ధర ₹1,180</strong> మాత్రమే</p>');
is('__bold__ and ~~old~~ and **bold with *slanted* in it**', '<p><strong>bold</strong> and <s>old</s> and <strong>bold with <em>slanted</em> in it</strong></p>');
for (const plain of ['2 * 3 * 4 = 24', 'snake_case_name and other_name', '5*3 and 6*2', 'a ** b', 'C:\\new_folder\\my_file', 'call *123# for the balance', '5 > 3', '* ', '#hashtag', '1.5 litres', '-5 degrees'])
  is(plain, `<p>${escape(plain.trim())}</p>`, `"${plain}" has no formatting`);

// Links open outside the page; only web addresses are links.
is('see [the site](https://www.gst.gov.in/rates).', '<p>see <a https://www.gst.gov.in/rates>the site</a>.</p>');
is('https://example.com/a_b_c/ is it.', '<p><a https://example.com/a_b_c/>example.com/a_b_c</a> is it.</p>');
is('[x](javascript:alert(1)) [y](data:text/html,1)', '<p>[x](javascript:alert(1)) [y](data:text/html,1)</p>', 'no address that runs something');
{ const box = element('box'); win.KalkiText.render(box, '[a](https://example.com)'); const a = box.children[0].children[0]; assert.deepEqual([a.target, a.rel], ['_blank', 'noopener noreferrer']); }

// Never HTML
is('<img src=x onerror=alert(1)> <b>hi</b>', '<p>&lt;img src=x onerror=alert(1)> &lt;b>hi&lt;/b></p>');
assert.doesNotMatch(read('frontend/rich-text.js'), /innerHTML|insertAdjacentHTML|outerHTML|document\.write|DOMParser/);

// Lists, titles, lines, quotes, tables
is('You need:\n- rice\n- dal\n  soaked\n\nWhat to do\n1. Soak\n2. Grind', '<p>You need:</p><ul><li>rice</li><li>dal<br></br>soaked</li></ul><p>What to do</p><ol><li>Soak</li><li>Grind</li></ol>');
is('1. Day one\n   - walk\n   - swim\n2. Day two', '<ol><li>Day one<ul><li>walk</li><li>swim</li></ul></li><li>Day two</li></ol>');
is('* one\n\n* two', '<ul><li>one</li><li>two</li></ul>', 'an empty line between items keeps one list');
is('3. third\n4. fourth', '<ol 3><li>third</li><li>fourth</li></ol>', 'numbers go on where the AI left off');
is('- a\n1. b', '<ul><li>a</li></ul><ol><li>b</li></ol>');
is('# Big\n### **Small**\ntext', '<h3>Big</h3><h4>Small</h4><p>text</p>');
is('a\n\n---\n\nb', '<p>a</p><hr></hr><p>b</p>');
is('> Rates change\n> often', '<blockquote>Rates change<br></br>often</blockquote>');
is('| Item | Rate |\n|---|:-:|\n| Milk | **0%** |\nDone', '<div><table><thead><tr><th>Item</th><th>Rate</th></tr></thead><tbody><tr><td>Milk</td><td><strong>0%</strong></td></tr></tbody></table></div><p>Done</p>');
is('yes | no', '<p>yes | no</p>', 'one line with a bar is no table');

// Code keeps every sign, and Copy copies exactly that.
const code = 'def f(a):\n    return a ** 2  # **not bold**';
is(`Look:\n\`\`\`python\n${code}\n\`\`\`\nThat is all.`, `<p>Look:</p><div><header><span>python</span><button>Copy</button></header><pre><code>${escape(code)}</code></pre></div><p>That is all.</p>`);
is('```\nnot closed yet', '<div><header><span>Code</span><button>Copy</button></header><pre><code>not closed yet</code></pre></div>');

// While it is still being written: no signs flash up.
for (const [part, html] of [['Take **2 ta', '<p>Take <strong>2 ta</strong></p>'], ['Take **2 tablets*', '<p>Take <strong>2 tablets</strong></p>'], ['Take **', '<p>Take</p>'], ['Use `gi', '<p>Use <code>gi</code></p>'], ['Buy:\n-', '<p>Buy:</p>'], ['Buy:\n- mi', '<p>Buy:</p><ul><li>mi</li></ul>'],
  ['Steps\n##', '<p>Steps</p>'], ['one\n**', '<p>one</p>'], ['**done** now', '<p><strong>done</strong> now</p>']]) assert.equal(shown(part, true), html, `still writing: ${part}`);
assert.equal(shown('', true), '<p></p>');

// An awkward text is shown quickly and whole.
const t = Date.now(), hard = `${'*a _b [c '.repeat(3000)}${'#'.repeat(3000)}`;
assert.equal(shown(hard).replace(/<\/?\w+[^>]*>/g, '').length > hard.length * 0.9, true);
assert.ok(Date.now() - t < 1500, `took ${Date.now() - t} ms`);

(async () => {
  const box = element('box'); win.KalkiText.render(box, `\`\`\`\n${code}\n\`\`\``);
  await box.children[0].children[0].children[1].listeners.click();
  assert.deepEqual(copied, [code]);

  // The page uses it for the AI's words only, and the home page's buttons and lines fit the scripts.
  const index = read('frontend/index.html'), script = read('frontend/script.js');
  assert.ok(index.indexOf('rich-text.js?v=') > 0 && index.indexOf('rich-text.js?v=') < index.indexOf('script.js?v=byok'), 'loaded before script.js');
  assert.match(script, /if \(type === "user"\) message\.appendChild\(document\.createTextNode\(text\)\)/, "the owner's own words stay as typed");
  for (const css of [...index.matchAll(/(?:href|src)="([\w./-]+\.(?:css|js|svg|woff2))/g)].map((m) => m[1])) assert.ok(fs.existsSync(path.join(ROOT, 'frontend', css)), `${css} is there`);
  for (const page of ['settings.html', 'connectors.html', 'admin.html']) for (const [, file] of read(`frontend/${page}`).matchAll(/(?:href|src)="([\w./-]+\.(?:css|js|svg|woff2|html))/g)) assert.ok(fs.existsSync(path.join(ROOT, 'frontend', file)), `${page}: ${file} is there`);
  for (const [, file] of read('frontend/theme.css').matchAll(/url\("(fonts\/[^"]+)"\)/g)) assert.ok(fs.statSync(path.join(ROOT, 'frontend', file)).size > 10000, file);
  assert.match(read('frontend/fonts/OFL.txt'), /SIL Open Font License, Version 1\.1/, "the fonts' licence goes with them");
  console.log('rich-text: ok');
})().catch((e) => { console.error(e); process.exit(1); });
