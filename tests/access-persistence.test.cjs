// Beta users and usage are written to the token store and read back after a restart (simulated by reloading the
// module while the store keeps its data, as Redis would).
const assert = require('node:assert/strict');
const path = require('node:path');

const modulePath = path.join(__dirname, '..', 'backend', 'auth-entitlements.js');

(async () => {
  delete process.env.REDIS_URL;
  let ACCESS = require(modulePath);
  await ACCESS.ready;
  ACCESS.updateUser('ravi@example.com', { email: 'ravi@example.com', phone: '+91 98765 43210', betaStatus: 'approved' });
  ACCESS.recordUsage('ravi@example.com', 'assistant.core', 3);
  await ACCESS.flush();

  delete require.cache[modulePath]; // "restart": a fresh module, same store
  ACCESS = require(modulePath);
  await ACCESS.ready;
  const user = ACCESS.listUsers().find((u) => u.id === 'ravi@example.com');
  assert.ok(user, 'user survives a restart');
  assert.equal(user.betaStatus, 'approved');
  assert.equal(user.phoneMasked, '*********3210');
  assert.equal(ACCESS.usageFor('ravi@example.com')[0].count, 3);
  assert.equal(ACCESS.entitlement('ravi@example.com').active, true);
  assert.equal(ACCESS.storage, 'process-memory');
  console.log('access persistence tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
