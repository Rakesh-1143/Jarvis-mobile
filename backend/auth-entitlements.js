'use strict';

// KALKI access foundation: beta users, plans and monthly usage.
// Users and usage are saved in the same store as Google tokens (Render Key Value / Redis when REDIS_URL is set),
// so they survive restarts and deploys. Without REDIS_URL they live in memory only, and `storage` says so.
const crypto = require('node:crypto');
const store = require('./token-storage');

const PLANS = Object.freeze({
  beta: { id: 'beta', name: 'Private Beta', active: true, features: ['assistant.core', 'assistant.explicit_actions'], limits: { commandsPerMonth: 500, connectedProviders: 3 } },
  free: { id: 'free', name: 'Free', active: false, features: [], limits: { commandsPerMonth: 0, connectedProviders: 0 } },
  pro: { id: 'pro', name: 'Pro', active: false, features: [], limits: { commandsPerMonth: 0, connectedProviders: 0 } }
});
const ACCESS_STATES = ['pending', 'approved', 'suspended', 'revoked'];
const SUBSCRIPTION_STATES = ['none', 'trialing', 'active', 'past_due', 'canceled'];
const USERS_KEY = 'access:users';
const USAGE_KEY = 'access:usage';
const storage = process.env.REDIS_URL ? 'redis' : 'process-memory';

const users = new Map();
const usage = new Map();

function now() { return new Date().toISOString(); }
function normalizeEmail(value) { return String(value || '').trim().toLowerCase().slice(0, 254); }
function maskPhone(value) {
  const s = String(value || '').replace(/[^+\d]/g, '');
  return s.length >= 4 ? `${'*'.repeat(Math.max(0, s.length - 4))}${s.slice(-4)}` : '';
}
function userId(req) { return String(req.headers['x-kalki-user-id'] || req.headers['x-jarvis-user'] || 'anonymous').slice(0, 160); }
function hash(value) { return crypto.createHash('sha256').update(String(value)).digest('hex'); }

// ---------- saving ----------

let saveTimer = null;
let saving = Promise.resolve();
/** Writes users and usage soon (changes within 200 ms are saved together). */
function scheduleSave() {
  if (saveTimer) return;
  saveTimer = setTimeout(() => {
    saveTimer = null;
    saving = saving.then(saveNow).catch((e) => console.error('Access store save failed:', e.message));
  }, 200);
  if (saveTimer.unref) saveTimer.unref();
}
async function saveNow() {
  // Never write before the saved data was read: that would replace everyone saved with only this run's changes.
  if (!loaded) { changedBeforeLoad = true; console.error('Access store not read yet: changes are kept in memory and will be saved once it can be read.'); return; }
  try {
    // Strict: if Redis is configured but the write fails, keep the changes marked unsaved and try again shortly.
    await store.setStrict(USERS_KEY, JSON.stringify([...users.values()]));
    await store.setStrict(USAGE_KEY, JSON.stringify([...usage.entries()]));
  } catch (e) {
    console.error('Access store save failed, retrying in 30 s:', e.message);
    const retry = setTimeout(scheduleSave, RETRY_MS);
    if (retry.unref) retry.unref();
  }
}

let loaded = false;
let changedBeforeLoad = false;
const parseList = (raw, key) => {
  try { const v = JSON.parse(raw || '[]'); return Array.isArray(v) ? v : []; }
  catch (e) { console.error(`Access store record ${key} is corrupt and is ignored:`, e.message); return []; }
};
/** Reads saved users and usage. Throws if the store can't be reached. Saved records win over ones made meanwhile. */
async function load() {
  const savedUsers = parseList(await store.getStrict(USERS_KEY), USERS_KEY);
  const savedUsage = parseList(await store.getStrict(USAGE_KEY), USAGE_KEY);
  // Saved records win: a record made while the store was unreachable (for example a public beta request with an
  // approved user's email) must never replace what was saved. Only ids that are new are kept from memory.
  for (const u of savedUsers) if (u && typeof u.id === 'string') users.set(u.id, u);
  // Usage counted while the store was unreachable is added to, not replaced by, the saved count (quotas stay honest).
  for (const row of savedUsage) {
    if (!Array.isArray(row) || typeof row[0] !== 'string' || !row[1]) continue;
    const mine = usage.get(row[0]);
    usage.set(row[0], mine ? { ...row[1], count: Math.max(Number(row[1].count) || 0, 0) + (Number(mine.count) || 0) } : row[1]);
  }
  loaded = true;
  if (changedBeforeLoad) { changedBeforeLoad = false; scheduleSave(); }
}
const RETRY_MS = Number(process.env.ACCESS_STORE_RETRY_MS) || 30000;
/** Loads at start, with a few quick retries; if the store stays unreachable, keeps retrying in the background. */
const ready = (async () => {
  for (let attempt = 1; attempt <= 3; attempt++) {
    try { await load(); return; }
    catch (e) { console.error(`Access store could not be read (try ${attempt} of 3):`, e.message); }
    await new Promise((r) => setTimeout(r, Math.min(RETRY_MS, 500 * attempt)));
  }
  const timer = setInterval(() => { load().then(() => clearInterval(timer), (e) => console.error('Access store still unreachable:', e.message)); }, RETRY_MS);
  if (timer.unref) timer.unref();
})();
/** Waits until pending changes are written (used by tests and on shutdown). */
async function flush() {
  if (saveTimer) { clearTimeout(saveTimer); saveTimer = null; saving = saving.then(saveNow); }
  await saving;
}

// ---------- users ----------

function getUser(id, seed = {}) {
  id = String(id).slice(0, 160);
  if (!users.has(id)) {
    users.set(id, {
      id,
      email: normalizeEmail(seed.email) || (id.includes('@') ? normalizeEmail(id) : ''),
      phoneMasked: maskPhone(seed.phone),
      emailVerified: false,
      betaStatus: 'pending',
      planId: 'beta',
      entitlement: 'assistant.core',
      subscriptionState: 'none',
      subscriptionStartedAt: null,
      subscriptionEndsAt: null,
      lastLoginAt: null,
      connectorPermissions: {},
      createdAt: now(),
      updatedAt: now()
    });
    scheduleSave();
  }
  return users.get(id);
}

function sanitizeUserPatch(body = {}) {
  const p = {};
  if (body.email !== undefined) p.email = normalizeEmail(body.email);
  if (body.phone !== undefined) p.phoneMasked = maskPhone(body.phone);
  if (typeof body.emailVerified === 'boolean') p.emailVerified = body.emailVerified;
  if (ACCESS_STATES.includes(body.betaStatus)) p.betaStatus = body.betaStatus;
  if (PLANS[body.planId]) p.planId = body.planId;
  if (typeof body.entitlement === 'string') p.entitlement = body.entitlement.slice(0, 80);
  if (SUBSCRIPTION_STATES.includes(body.subscriptionState)) p.subscriptionState = body.subscriptionState;
  if (body.subscriptionStartedAt === null || typeof body.subscriptionStartedAt === 'string') p.subscriptionStartedAt = body.subscriptionStartedAt;
  if (body.subscriptionEndsAt === null || typeof body.subscriptionEndsAt === 'string') p.subscriptionEndsAt = body.subscriptionEndsAt;
  if (body.connectorPermissions && typeof body.connectorPermissions === 'object') {
    p.connectorPermissions = Object.fromEntries(Object.entries(body.connectorPermissions).filter(([k, v]) => /^[a-z0-9_-]{1,40}$/i.test(k) && typeof v === 'boolean'));
  }
  return p;
}

function publicUser(user) {
  const { phone, ...safe } = user;
  return { ...safe, phoneMasked: user.phoneMasked || '' };
}
function listUsers() { return [...users.values()].map(publicUser).sort((a, b) => b.updatedAt.localeCompare(a.updatedAt)); }
function updateUser(id, patch) {
  const user = getUser(id, patch);
  Object.assign(user, sanitizeUserPatch(patch), { updatedAt: now() });
  scheduleSave();
  return publicUser(user);
}
function markLogin(id) {
  const user = getUser(id);
  user.lastLoginAt = now();
  user.updatedAt = now();
  scheduleSave();
  return publicUser(user);
}

// ---------- plans and usage ----------

function entitlement(id) {
  const user = getUser(id);
  const plan = PLANS[user.planId] || PLANS.free;
  return {
    userId: id,
    email: user.email,
    betaStatus: user.betaStatus,
    entitlement: user.entitlement,
    plan: { ...plan },
    active: user.betaStatus === 'approved' && plan.active && user.subscriptionState !== 'canceled',
    source: storage
  };
}
function setBetaStatus(id, status) {
  if (!ACCESS_STATES.includes(status)) throw new Error('Invalid access status');
  updateUser(id, { betaStatus: status });
  return entitlement(id);
}
/** Deletes a user and all their usage rows (privacy request). True if there was anything to delete. */
function deleteUser(id) {
  id = String(id || '').trim().toLowerCase();
  let found = users.delete(id);
  for (const k of [...usage.keys()]) if (k.startsWith(`${id}:`)) { usage.delete(k); found = true; }
  if (found) scheduleSave();
  return found;
}
function recordUsage(id, feature, amount = 1) {
  const period = now().slice(0, 7);
  const key = `${id}:${feature}:${period}`;
  const row = usage.get(key) || { userId: id, feature, period, count: 0 };
  row.count += Math.max(0, Number(amount) || 0);
  usage.set(key, row);
  scheduleSave();
  return row;
}
function usageFor(id) { return [...usage.values()].filter((row) => row.userId === id); }
function canUse(id, feature) {
  const e = entitlement(id);
  return { allowed: e.active && e.plan.features.includes(feature), reason: e.active ? 'feature_not_in_plan' : 'beta_access_not_approved', entitlement: e };
}
function requireBetaAccess(req, res) {
  const id = userId(req);
  const result = entitlement(id);
  if (result.active) return true;
  res.writeHead(403, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' });
  res.end(JSON.stringify({ ok: false, code: 'BETA_ACCESS_REQUIRED', message: 'KALKI private beta access is not approved for this user.', entitlement: result }));
  return false;
}

module.exports = {
  PLANS, ACCESS_STATES, SUBSCRIPTION_STATES, userId, hash, entitlement, setBetaStatus, recordUsage, usageFor, canUse,
  requireBetaAccess, getUser, listUsers, updateUser, markLogin, publicUser, sanitizeUserPatch, storage, ready, flush,
  isLoaded: () => loaded, deleteUser
};
