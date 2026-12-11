'use strict';
// Desktop agent pairing and approve-first actions (frontend/desktop-link.js) with a fake page and fake fetch.
const assert = require('node:assert/strict');
const { create, TOKEN_KEY } = require('../frontend/desktop-link.js');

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

  // The token lives in sessionStorage (this tab only): a reload keeps the pairing, Disconnect and a 401 clear it.
  const memoryStore = () => { const m = new Map(); return { m, getItem: (k) => (m.has(k) ? m.get(k) : null), setItem: (k, v) => m.set(k, String(v)), removeItem: (k) => m.delete(k) }; };
  const tab = memoryStore();
  const opts = (more) => Object.assign({ chatBox: el(), status: el('p'), codeInput: el('input'), pairButton: el('button'), unpairButton: el('button'),
    openSettings() {}, normalizeCommand: (t) => t.trim(), agentUrl: 'http://127.0.0.1:43187', fetchImpl, doc, secure: () => true, storage: tab }, more);
  const first = opts();
  const p1 = create(first);
  first.codeInput.value = '87654321';
  next = [reply({ ok: true, token: 'tok-tab' })];
  await p1.pair();
  assert.equal(tab.getItem(TOKEN_KEY), 'tok-tab');
  const reloaded = opts();
  const p2 = create(reloaded);
  assert.equal(p2.paired(), true, 'a reload in the same tab stays paired');
  assert.match(reloaded.status.textContent, /Paired in this browser tab/);
  next = [reply({ ok: true, message: 'Opened Calculator.' })];
  await p2.execute('calculator');
  assert.equal(calls[calls.length - 1].opts.headers.Authorization, 'Bearer tok-tab');
  next = [reply({ ok: true, message: 'Disconnected.' })];
  await reloaded.unpairButton.listeners.click();
  assert.equal(p2.paired(), false);
  assert.equal(tab.getItem(TOKEN_KEY), null, 'Disconnect clears the saved token');
  tab.setItem(TOKEN_KEY, 'tok-old');
  const p3 = create(opts());
  next = [reply({ ok: false, message: 'Pair this desktop again in KALKI Settings.' }, 401)];
  await assert.rejects(p3.execute('notes'));
  assert.equal(tab.getItem(TOKEN_KEY), null, 'a refused token is cleared');
  // Blocked storage: pairing still works for this page.
  const blocked = { getItem() { throw new Error('blocked'); }, setItem() { throw new Error('blocked'); }, removeItem() { throw new Error('blocked'); } };
  const b = opts({ storage: blocked });
  const p4 = create(b);
  b.codeInput.value = '11112222';
  next = [reply({ ok: true, token: 'tok-mem' })];
  await p4.pair();
  assert.equal(p4.paired(), true);

  // 409 (already paired) and 410 (code expired): say how to get a new code from the agent.
  for (const code of [409, 410]) {
    const o = opts({ storage: memoryStore() });
    const p = create(o);
    o.codeInput.value = '12345678';
    next = [reply({ ok: false, message: 'agent text' }, code)];
    await p.pair();
    assert.equal(p.paired(), false);
    assert.ok(o.status.classList.set.has('is-error'));
    assert.match(o.status.textContent, /type n and press Enter for a new code/, String(code));
    assert.match(o.status.textContent, code === 409 ? /already paired/ : /expired/);
  }
  console.log('Desktop link tests passed (fake agent, no network).');
})().catch((e) => { console.error(e); process.exit(1); });
