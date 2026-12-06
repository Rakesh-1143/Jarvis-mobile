'use strict';
// Desktop agent pairing and approve-first actions (frontend/desktop-link.js) with a fake page and fake fetch.
const assert = require('node:assert/strict');
const { create } = require('../frontend/desktop-link.js');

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
const doc = { createElement: el, body: el('body') };
const find = (node, cls) => node.className === cls ? node : node.children.map((c) => find(c, cls)).find(Boolean);
const reply = (data, status = 200) => ({ ok: status < 300, status, json: async () => data });

(async () => {
  const calls = [];
  let next = [];
  const fetchImpl = async (url, opts) => { calls.push({ url, opts }); return next.shift(); };
  const chatBox = el(), status = el('p'), codeInput = el('input'), pairButton = el('button'), unpairButton = el('button');
  const d = create({ chatBox, status, codeInput, pairButton, unpairButton, openSettings() {}, normalizeCommand: (t) => t.trim(),
    agentUrl: 'http://127.0.0.1:43187', fetchImpl, doc, secure: () => true });

  // Only plain "open calculator / notes / browser" requests become desktop actions.
  assert.deepEqual(d.detectAction('open calculator'), { id: 'calculator', label: 'Calculator' });
  assert.equal(d.detectAction('notepad open').id, 'notes');
  assert.equal(d.detectAction('please launch the browser please').id, 'browser');
  assert.equal(d.detectAction('open calculator and delete my files'), null);
  assert.equal(d.detectAction('what is a calculator'), null);

  // A bad code never reaches the agent.
  codeInput.value = '12ab';
  await d.pair();
  assert.equal(calls.length, 0);
  assert.ok(status.classList.set.has('is-error'));

  // Nothing runs before pairing, and the card asks for approval first.
  await assert.rejects(d.execute('calculator'), /Pair this desktop/);
  d.showApprovalCard({ id: 'calculator', label: 'Calculator' });
  const card = chatBox.children[0];
  assert.equal(card.dataset.desktopState, 'pending');
  assert.equal(find(card, 'desktop-approve-button').disabled, true);

  // Pairing keeps the token in memory and sends it only to the agent.
  codeInput.value = '12345678';
  next = [reply({ ok: true, token: 'tok-test' })];
  await d.pair();
  assert.equal(d.paired(), true);
  assert.equal(codeInput.value, '');
  assert.equal(JSON.parse(calls[0].opts.body).code, '12345678');

  next = [reply({ ok: true, message: 'Opened Calculator.' })];
  assert.equal(await d.execute('calculator'), 'Opened Calculator.');
  assert.equal(calls[1].opts.headers.Authorization, 'Bearer tok-test');

  // A 401 drops the pairing.
  next = [reply({ ok: false, message: 'expired' }, 401)];
  await assert.rejects(d.execute('calculator'), /expired/);
  assert.equal(d.paired(), false);

  // Cancel never calls the agent.
  const before = calls.length;
  d.showApprovalCard({ id: 'notes', label: 'the text editor' });
  const card2 = chatBox.children[1];
  find(card2, 'desktop-cancel-button').listeners.click();
  assert.equal(card2.dataset.desktopState, 'cancelled');
  assert.equal(calls.length, before);
  console.log('Desktop link tests passed (fake agent, no network).');
})().catch((e) => { console.error(e); process.exit(1); });
