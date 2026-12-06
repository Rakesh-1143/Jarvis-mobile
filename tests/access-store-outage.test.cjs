'use strict';
// A Redis outage at start must never be taken as "no users": nothing is written until the saved list was read,
// and changes made meanwhile are merged in and saved once it can be read.
const assert = require('node:assert/strict');
const path = require('node:path');

process.env.ACCESS_STORE_RETRY_MS = '20';
const store = require('../backend/token-storage');
const modulePath = path.join(__dirname, '..', 'backend', 'auth-entitlements.js');
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

(async () => {
  delete process.env.REDIS_URL;
  // What Redis holds from before the restart.
  await store.set('access:users', JSON.stringify([{ id: 'old@example.com', email: 'old@example.com', betaStatus: 'approved' }]));
  await store.set('access:usage', JSON.stringify([]));

  const realGetStrict = store.getStrict;
  let down = true;
  store.getStrict = async (k) => { if (down) throw new Error('Redis unreachable'); return realGetStrict(k); };
  const writes = [];
  const realSet = store.set;
  store.set = async (k, v) => { writes.push(k); return realSet(k, v); };
  const quiet = console.error; console.error = () => {};
  try {
    const ACCESS = require(modulePath);
    await ACCESS.ready;
    assert.equal(ACCESS.isLoaded(), false);

    // A new beta request during the outage is kept in memory but not written over the saved list.
    ACCESS.updateUser('new@example.com', { email: 'new@example.com' });
    // Someone sends a beta request with the approved user's email while the list is unknown.
    ACCESS.getUser('old@example.com', { email: 'old@example.com' });
    await ACCESS.flush();
    assert.deepEqual(writes, [], 'nothing written while the saved list is unknown');

    // Redis comes back: the background retry loads, merges and saves both users.
    down = false;
    for (let i = 0; i < 50 && !ACCESS.isLoaded(); i++) await wait(10);
    assert.equal(ACCESS.isLoaded(), true);
    await wait(250);
    await ACCESS.flush();
    const saved = JSON.parse(await realGetStrict('access:users')).map((u) => u.id).sort();
    assert.deepEqual(saved, ['new@example.com', 'old@example.com']);
    assert.equal(ACCESS.listUsers().find((u) => u.id === 'old@example.com').betaStatus, 'approved');
  } finally {
    console.error = quiet;
    store.getStrict = realGetStrict; store.set = realSet;
  }
  console.log('access store outage tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
