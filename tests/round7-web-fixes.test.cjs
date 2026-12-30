'use strict';
// Round 7 web fixes: desktop card when the agent is down, settings switches that save at once, keyboard and
// screen-reader support for the menus, and docs that match the code. Run: node tests/round7-web-fixes.test.cjs
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { create, isNetworkError } = require('../frontend/desktop-link.js');
const read = (f) => fs.readFileSync(path.join(__dirname, '..', f), 'utf8');

function el(tag = 'div') {
  const e = {
    tag, children: [], listeners: {}, dataset: {}, textContent: '', disabled: false, value: '', className: '',
    classList: { set: new Set(), toggle(c, on) { on ? this.set.add(c) : this.set.delete(c); }, add(c) { this.set.add(c); } },
    append(...c) { e.children.push(...c); }, appendChild(c) { e.children.push(c); }, remove() { e.removed = true; },
    addEventListener(type, fn) { e.listeners[type] = fn; }, setAttribute() {}, focus() {},
    querySelectorAll() { return []; }, querySelector() { return null; }
  };
  return e;
}
const find = (node, cls) => node.className === cls ? node : node.children.map((c) => find(c, cls)).find(Boolean);

(async () => {
  // B3: the agent not running shows a plain message, and both buttons work again.
  assert.equal(isNetworkError(new TypeError('Failed to fetch')), true);
  assert.equal(isNetworkError(Object.assign(new Error('The operation was aborted.'), { name: 'AbortError' })), true);
  assert.equal(isNetworkError(new Error('Desktop action was not completed.')), false);
  let mode = 'down';
  const fetchImpl = async () => {
    if (mode === 'down') throw new TypeError('Failed to fetch');
    if (mode === 'refused') return { ok: false, status: 500, json: async () => ({ ok: false, message: 'Calculator is not installed.' }) };
    return { ok: true, status: 200, json: async () => ({ ok: true, message: 'Opened Calculator.' }) };
  };
  const storage = { v: 'tok', getItem() { return this.v; }, setItem(k, v) { this.v = v; }, removeItem() { this.v = null; } };
  const chatBox = el(), doc = { createElement: el, body: el('body') };
  const d = create({ chatBox, status: el('p'), codeInput: el('input'), pairButton: el('button'), unpairButton: el('button'), openSettings() {},
    normalizeCommand: (t) => t, agentUrl: 'http://127.0.0.1:43187', fetchImpl, doc, secure: () => true, storage });
  d.showApprovalCard({ id: 'calculator', label: 'Calculator' });
  const card = chatBox.children[0];
  const approve = find(card, 'desktop-approve-button'), cancel = find(card, 'desktop-cancel-button'), status = find(card, 'desktop-action-status');
  await approve.listeners.click();
  assert.equal(status.textContent, 'Desktop agent not reachable. Start it, then tap Approve again.');
  assert.equal(approve.disabled, false); assert.equal(cancel.disabled, false);
  mode = 'refused';
  await approve.listeners.click();
  assert.equal(status.textContent, 'Calculator is not installed.');
  assert.equal(approve.disabled, false); assert.equal(cancel.disabled, false);
  mode = 'up';
  await approve.listeners.click();
  assert.equal(status.textContent, 'Opened Calculator.'); assert.equal(card.dataset.desktopState, 'completed');

  // B3 docs: closing the tab does not unpair the agent; EVERYDAY_TOOLS describes the tools that exist now.
  const docs = read('docs.html');
  assert.doesNotMatch(docs, /Closing the tab or the companion window ends it too/);
  assert.match(docs, /Closing only the KALKI tab does not/);
  const tools = read('EVERYDAY_TOOLS.md');
  assert.doesNotMatch(tools, /Weather, tech news, word meaning, and English→Telugu translation intentionally return/);
  assert.doesNotMatch(tools, /^Time uses Asia\/Kolkata;/m);
  for (const word of ['Open-Meteo', 'Hacker News', 'Free Dictionary', 'time zone the page sends']) assert.ok(tools.includes(word), word);

  // B2: each conversation switch saves on change, merged with what is stored, inside try/catch.
  const settings = read('frontend/settings.html');
  assert.match(settings, /\['followups-toggle','greeting-toggle'\]\.forEach\(id=>document\.getElementById\(id\)\.addEventListener\('change'/);
  assert.match(settings, /Object\.assign\(\{\},typeof cur==='object'\?cur:\{\}/);
  assert.match(settings, /id="conversation-status"/);

  // B4: the closed side menu is inert and hidden; Escape closes menus; aria-expanded follows; arrow keys in role="menu".
  const index = read('frontend/index.html');
  assert.match(index, /<aside id="side-menu" class="side-sheet" aria-label="Navigation" inert aria-hidden="true">/);
  assert.match(index, /menu-button" type="button" aria-label="Open menu" aria-expanded="false" aria-controls="side-menu"/);
  assert.match(index, /sheet\.inert = !open/);
  assert.match(index, /menu\?\.setAttribute\('aria-expanded', String\(open\)\)/);
  assert.match(index, /event\.key !== 'Escape'/);
  assert.match(index, /ArrowDown: at \+ 1, ArrowUp: at - 1, Home: 0, End: items\.length - 1/);
  assert.match(read('frontend/chat.css'), /\.side-sheet \{ visibility: hidden;[^}]*\}\n\.menu-open \.side-sheet \{ visibility: visible;/);
  // Changed scripts carry new cache tags.
  for (const tag of ['automation.js?v=automation-2', 'desktop-link.js?v=pairing-3', 'gemini-chat.js?v=byok-claude-9', 'theme.css?v=4', 'chat.css?v=1']) assert.ok(index.includes(tag), tag);
  assert.ok(read('frontend/script.js').split('\n').length <= 921, 'script.js stays within its line budget');
  console.log('round7 web fixes tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
