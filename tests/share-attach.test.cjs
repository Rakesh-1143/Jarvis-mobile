'use strict';
// Files shared to KALKI from another Android app reach the AI (frontend/share-attach.js), and each provider's file types
// are checked before anything is sent (frontend/gemini-chat.js). No network, no real key.
const assert = require('node:assert/strict');
const { plan, textToBase64, TEXT_SEND_LIMIT } = require('../frontend/share-attach.js');
const { ask, attachmentProblem, claudeMessages } = require('../frontend/gemini-chat.js');

const GEMINI = 'test-key-not-real', CLAUDE = 'sk-ant-test-not-real';
const problemFor = (key) => (type, name) => attachmentProblem(type, key, name);

(async () => {
  // An image becomes the same pending file the + button makes, with a one-line question for the composer.
  const img = plan({ content: { name: 'photo.jpg', mimeType: 'image/jpeg', kind: 'image', base64: 'AAAA' } }, problemFor(GEMINI));
  assert.deepEqual({ name: img.file.name, mimeType: img.file.mimeType, data: img.file.data }, { name: 'photo.jpg', mimeType: 'image/jpeg', data: 'AAAA' });
  assert.equal(img.draft, "Here's a shared image: photo.jpg. What would you like me to do with it?");
  assert.ok(!/\n/.test(img.draft));

  const pdf = plan({ content: { name: 'report.pdf', mimeType: 'application/pdf', kind: 'pdf', base64: 'JVBERi0=' } }, problemFor(CLAUDE));
  assert.match(pdf.draft, /shared PDF: report\.pdf/);

  // Text: the file goes to the AI as text/plain, cut to the send limit; the composer only gets the question.
  const long = 'నమస్తే '.repeat(3000);
  const txt = plan({ content: { name: 'notes.txt', mimeType: 'text/plain', kind: 'text', text: long, truncated: false } });
  assert.equal(Buffer.from(txt.file.data, 'base64').toString('utf8'), long.slice(0, TEXT_SEND_LIMIT));
  assert.match(txt.status, /first 8,000 characters/);
  assert.ok(txt.draft.length < 200);
  assert.equal(Buffer.from(textToBase64('héllo'), 'base64').toString('utf8'), 'héllo');
  assert.match(plan({ content: { name: 'e.txt', mimeType: 'text/plain', kind: 'text', text: '  ' } }).problem, /empty/);

  // Too big, unsupported by the provider, or no content: a clear message or nothing at all.
  assert.match(plan({ contentSkipped: { name: 'big.pdf', limitBytes: 4194304, skipped: 'too_big' } }).problem, /too big.*4 MB/);
  const heic = plan({ content: { name: 'IMG.heic', mimeType: 'image/heic', kind: 'image', base64: 'AAAA' } }, problemFor(CLAUDE));
  assert.match(heic.problem, /Claude can't read IMG\.heic.*JPEG or PNG.*not attached/);
  assert.ok(plan({ content: { name: 'IMG.heic', mimeType: 'image/heic', kind: 'image', base64: 'AAAA' } }, problemFor(GEMINI)).file);
  assert.equal(plan({ files: [{ name: 'a.zip' }] }), null);

  // Provider support: Gemini inline_data reads PDF and HEIC, Claude reads PDF (document block) and GIF but not HEIC.
  assert.equal(attachmentProblem('application/pdf', GEMINI), '');
  assert.equal(attachmentProblem('application/pdf', CLAUDE), '');
  assert.equal(attachmentProblem('text/plain', CLAUDE), '');
  assert.match(attachmentProblem('image/gif', GEMINI), /Gemini can't read/);
  assert.equal(attachmentProblem('image/gif', CLAUDE), '');
  assert.equal(claudeMessages([{ role: 'user', parts: [{ text: 'x' }, { inlineData: { mimeType: 'application/pdf', data: 'JVBERi0=' } }] }])[0].content[1].type, 'document');

  // An unreadable type stops before any request, with a message instead of a silent failure.
  let called = false;
  await assert.rejects(ask({ apiKey: CLAUDE, system: 's', fetchImpl: async () => { called = true; },
    contents: [{ role: 'user', parts: [{ text: 'look' }, { inlineData: { mimeType: 'image/heic', data: 'AAAA' } }] }] }), /can't read.*Nothing was sent/);
  assert.equal(called, false);

  // In the page, the summary written for an attached file wins over script.js's "Received <type>", which is set up on
  // DOMContentLoaded before this file's listener.
  {
    const vm = require('node:vm');
    const fs = require('node:fs');
    const path = require('node:path');
    const winListeners = {}, docListeners = {};
    const el = (id) => ({ id, textContent: '', value: '' });
    const els = { 'share-summary': el('share-summary'), msg: el('msg'), 'voice-mode-status': el('voice-mode-status') };
    const doc = { readyState: 'loading', getElementById: (id) => els[id] || null,
      addEventListener: (type, fn) => { (docListeners[type] = docListeners[type] || []).push(fn); } };
    const win = { document: doc, localStorage: { getItem: () => '' }, btoa: (b) => Buffer.from(b, 'binary').toString('base64'), TextEncoder,
      addEventListener: (type, fn) => { (winListeners[type] = winListeners[type] || []).push(fn); } };
    // script.js (loaded first) registers its DOMContentLoaded set-up first.
    doc.addEventListener('DOMContentLoaded', () => win.addEventListener('kalki-share', (e) => { els['share-summary'].textContent = `Received ${e.detail.mimeType}`; }));
    const ctx = vm.createContext({ window: win, globalThis: win });
    vm.runInContext(fs.readFileSync(path.join(__dirname, '../frontend/share-attach.js'), 'utf8'), ctx);
    assert.equal((winListeners['kalki-share'] || []).length, 0, 'not installed before DOMContentLoaded');
    for (const fn of docListeners.DOMContentLoaded) fn();
    const detail = { mimeType: 'image/jpeg', content: { name: 'photo.jpg', mimeType: 'image/jpeg', kind: 'image', base64: 'AAAA' } };
    for (const fn of winListeners['kalki-share']) fn({ detail });
    assert.equal(els['share-summary'].textContent, 'photo.jpg is attached to your next message.');
    assert.equal(win.kalkiPendingFile.name, 'photo.jpg');
  }

  console.log('share-attach tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
