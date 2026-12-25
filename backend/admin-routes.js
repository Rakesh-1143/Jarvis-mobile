'use strict';
// Routes used by frontend/admin.html (Admin dashboard) and documented in DEPLOYMENT.md and README.md.
// They connect the existing access (auth-entitlements), billing and WhatsApp-policy modules to the server.
//
// Rules:
// - Every /api/admin/* and WhatsApp control route needs the server token (Authorization: Bearer JARVIS_API_TOKEN).
// - Public routes only read safe status or record a *pending* beta request; nothing here approves access,
//   charges money, or sends a WhatsApp message.
// - Users, usage and feature flags are kept in Redis when REDIS_URL is set (the same store as Google tokens),
//   otherwise in memory. The audit log lives in server memory only (reset on restart).
const ACCESS = require('./auth-entitlements');
const BILLING = require('./billing');
const WA = require('./whatsapp-bridge');
const store = require('./token-storage');

const MAX_USERS = 1000;
// Public beta requests get their own smaller share, so strangers can never fill the list the admin needs.
const MAX_PUBLIC_REQUESTS = 500;
const EMAIL = /^[^\s@]{1,64}@[^\s@]{1,190}\.[^\s@]{2,}$/;
// Flags that really switch something. explicitActionOnly is a safety lock and always stays on.
const FLAG_DEFAULTS = Object.freeze({ explicitActionOnly: true, dailyDigest: true, keepAlive: true });
const LOCKED = new Set(['explicitActionOnly']);
const FLAGS_KEY = 'admin:flags';
const KNOWN_ADMIN_PATHS = new Set(['/api/admin/status', '/api/admin/audit-log', '/api/admin/feature-flags', '/api/admin/users', '/api/admin/beta-access',
  '/api/admin/logout', '/api/admin/logout-all', '/api/admin/privacy/export', '/api/admin/privacy/delete', '/api/admin/activation-keys',
  '/api/whatsapp/policy', '/api/whatsapp/bridge/audit']);

function createAdminRoutes({ authorized, isOwner = authorized, json, readBody, statusRows = async () => ({}), onFlagsChanged = () => {} }) {
  const auditLog = [];
  let flags = { ...FLAG_DEFAULTS };
  const audit = (event, details = {}) => { auditLog.unshift({ event, at: new Date().toISOString(), ...details }); auditLog.length = Math.min(auditLog.length, 200); };

  const ready = (async () => {
    try { const saved = JSON.parse((await store.get(FLAGS_KEY)) || '{}'); flags = cleanFlags({ ...flags, ...saved }); }
    catch (e) { console.error('Feature flags could not be read, using defaults:', e.message); }
    await ACCESS.ready; // saved beta users
    onFlagsChanged(flags);
  })();

  function cleanFlags(input) {
    const out = {};
    for (const [k, def] of Object.entries(FLAG_DEFAULTS)) out[k] = LOCKED.has(k) ? def : typeof input[k] === 'boolean' ? input[k] : def;
    return out;
  }
  const userExists = (id) => ACCESS.listUsers().some((u) => u.id === id);
  // Public reads must not create users (a stranger could fill memory), so unknown ids get a default answer.
  function safeEntitlement(id) {
    if (userExists(id)) return ACCESS.entitlement(id);
    return { userId: id, email: '', betaStatus: 'pending', entitlement: 'assistant.core', plan: { ...ACCESS.PLANS.beta }, active: false, source: ACCESS.storage };
  }

  async function handle(req, res, url) {
    const p = url.pathname, m = req.method;
    const deny = () => json(res, 401, { ok: false, message: 'Admin access requires the server token.' });
    if (p.startsWith('/api/beta/') || p === '/api/entitlements/status') await ACCESS.ready;

    // ---------- public, read-only or pending-only ----------
    // The full record (email, beta status, plan) only for the owner or admin; anyone else learns only whether access
    // is active, so the route can't be used to look up other people's accounts.
    if (m === 'GET' && (p === '/api/beta/access' || p === '/api/entitlements/status')) {
      const entitlement = safeEntitlement(ACCESS.userId(req));
      const full = Boolean(req.headers.authorization || req.headers['x-jarvis-key']) && isOwner(req);
      return json(res, 200, { ok: true, entitlement: full ? entitlement : { active: Boolean(entitlement.active) } }), true;
    }
    if (m === 'POST' && p === '/api/beta/access') {
      const body = await readBody(req);
      const email = String(body.email || '').trim().toLowerCase();
      if (!EMAIL.test(email)) return json(res, 400, { ok: false, message: 'A valid email is required.' }), true;
      // Until the saved list has been read we can't tell who already exists, so nothing is recorded.
      if (ACCESS.isLoaded && !ACCESS.isLoaded()) return json(res, 503, { ok: false, message: 'Beta requests are paused for a moment. Please try again shortly.' }), true;
      if (ACCESS.listUsers().filter((u) => u.betaStatus === 'pending').length >= MAX_PUBLIC_REQUESTS) return json(res, 503, { ok: false, message: 'Beta requests are full right now. Try again later.' }), true;
      if (!userExists(email)) {
        ACCESS.getUser(email, { email });
        audit('beta.requested', { user: email });
      }
      // The same answer for every email, so the form can't be used to find out who is approved, suspended or already listed.
      return json(res, 200, { ok: true, status: 'pending', message: 'Request recorded. An admin must approve it; nothing else changed.' }), true;
    }
    if (m === 'GET' && p === '/api/billing/status') return json(res, 200, { ok: true, billing: BILLING.status() }), true;
    if (m === 'POST' && p === '/api/billing/checkout') {
      const body = await readBody(req);
      const provider = BILLING.providers[body.provider] ? body.provider : 'razorpay';
      return json(res, 503, await BILLING.adapter(provider).createCheckout()), true;
    }
    // Chat names, rules and reply texts are for the admin only. A stranger's check also leaves no audit entry, so real
    // entries can't be pushed out of the admin's view.
    if (m === 'GET' && (p === '/api/whatsapp/bridge/status' || p === '/api/whatsapp/bridge/health')) {
      const admin = authorized(req);
      return json(res, 200, p.endsWith('/status') ? { ok: true, bridge: admin ? WA.status() : WA.publicStatus() } : WA.health({ record: admin })), true;
    }

    // ---------- protected ----------
    const adminPath = p.startsWith('/api/admin/') || p === '/api/whatsapp/policy' || /^\/api\/whatsapp\/bridge\/(?:pair|configure|controls|allowlist|rules|intake|audit)$/.test(p);
    if (!adminPath) return false;
    if (!authorized(req)) return deny(), true;
    await ready;

    if (m === 'GET' && p === '/api/admin/status') {
      return json(res, 200, { ok: true, status: await statusRows(flags), flags,
        persistence: { auditLog: 'process-memory', users: ACCESS.storage, flags: process.env.REDIS_URL ? 'redis' : 'process-memory' },
        note: 'Protected status only; secrets and token values are never returned.' }), true;
    }
    if (m === 'GET' && p === '/api/admin/audit-log') return json(res, 200, { ok: true, entries: auditLog.concat(WA.auditEntries().map((e) => ({ ...e, event: `whatsapp.${e.event}` }))).sort((a, b) => b.at.localeCompare(a.at)).slice(0, 100) }), true;
    if (m === 'POST' && p === '/api/admin/feature-flags') {
      const body = await readBody(req);
      const before = flags;
      flags = cleanFlags({ ...flags, ...body });
      try { await store.set(FLAGS_KEY, JSON.stringify(flags)); } catch (e) { console.error('Feature flags not saved (memory still has them):', e.message); }
      const changed = Object.keys(flags).filter((k) => flags[k] !== before[k]);
      audit('flags.updated', { changed: changed.join(', ') || 'none' });
      onFlagsChanged(flags);
      return json(res, 200, { ok: true, flags, changed }), true;
    }
    if (m === 'GET' && p === '/api/admin/users') return json(res, 200, { ok: true, users: ACCESS.listUsers(), storage: ACCESS.storage }), true;
    if (m === 'POST' && p === '/api/admin/users') {
      const body = await readBody(req);
      const email = String(body.email || '').trim().toLowerCase();
      if (!EMAIL.test(email)) return json(res, 400, { ok: false, message: 'A valid email is required.' }), true;
      if (userExists(email)) return json(res, 409, { ok: false, message: 'That user already exists.' }), true;
      if (ACCESS.listUsers().length >= MAX_USERS) return json(res, 503, { ok: false, message: `User limit (${MAX_USERS}) reached.` }), true;
      ACCESS.getUser(email, { email, phone: body.phone });
      audit('user.created', { user: email });
      return json(res, 201, { ok: true, user: ACCESS.listUsers().find((u) => u.id === email) }), true;
    }
    const userMatch = p.match(/^\/api\/admin\/users\/([^/]+)$/);
    if (m === 'PATCH' && userMatch) {
      let id;
      try { id = decodeURIComponent(userMatch[1]); } catch { return json(res, 400, { ok: false, message: 'The user id in the address is not valid.' }), true; }
      if (!userExists(id)) return json(res, 404, { ok: false, message: 'User not found.' }), true;
      const body = await readBody(req);
      const patch = {};
      if (body.betaStatus !== undefined) { if (!ACCESS.ACCESS_STATES.includes(body.betaStatus)) return json(res, 400, { ok: false, message: `betaStatus must be one of: ${ACCESS.ACCESS_STATES.join(', ')}.` }), true; patch.betaStatus = body.betaStatus; }
      if (typeof body.emailVerified === 'boolean') patch.emailVerified = body.emailVerified;
      const user = ACCESS.updateUser(id, patch);
      audit('user.updated', { user: id, ...patch });
      return json(res, 200, { ok: true, user }), true;
    }
    if (m === 'POST' && p === '/api/admin/beta-access') {
      const body = await readBody(req);
      const id = String(body.userId || body.email || '').trim().toLowerCase();
      if (!id || !userExists(id)) return json(res, 404, { ok: false, message: 'User not found.' }), true;
      try { const e = ACCESS.setBetaStatus(id, body.status || 'approved'); audit('beta.status_changed', { user: id, status: e.betaStatus }); return json(res, 200, { ok: true, entitlement: e }), true; }
      catch (error) { return json(res, 400, { ok: false, message: error.message }), true; }
    }
    if (m === 'POST' && (p === '/api/admin/logout' || p === '/api/admin/logout-all')) {
      audit(p.endsWith('all') ? 'admin.logout_all' : 'admin.logout');
      return json(res, 200, { ok: true, message: p.endsWith('all')
        ? 'Signed out here. Admin access uses the server token, so to lock out every device, change JARVIS_API_TOKEN on Render.'
        : 'Signed out. The token was only kept in this page’s memory.' }), true;
    }
    if (m === 'GET' && p === '/api/admin/privacy/export') {
      audit('privacy.export');
      const users = ACCESS.listUsers();
      return json(res, 200, { ok: true, message: `Export ready: ${users.length} user record(s) and ${auditLog.length} audit entries. Google tokens and feature flags are also stored; no messages or emails are.`, data: { users, audit: auditLog.slice(0, 200) } }), true;
    }
    if (m === 'POST' && p === '/api/admin/privacy/delete') {
      const body = await readBody(req);
      const id = String(body.userId || body.email || '').trim().toLowerCase();
      if (!id) return json(res, 400, { ok: false, deleted: false, message: 'Send the userId (email) to delete.' }), true;
      if (!ACCESS.isLoaded()) return json(res, 503, { ok: false, deleted: false, message: 'Saved users are not readable right now, so nothing was deleted. Try again shortly.' }), true;
      const deleted = ACCESS.deleteUser(id);
      await ACCESS.flush();
      audit('privacy.deleted', { user: id, deleted });
      return json(res, 200, { ok: true, deleted, message: deleted ? 'The user record and their usage were deleted, including the saved copy.' : 'No record was found for that user.' }), true;
    }
    if (m === 'GET' && p === '/api/whatsapp/policy') return json(res, 200, { ok: true, policy: WA.status() }), true;
    if (m === 'GET' && p === '/api/whatsapp/bridge/audit') return json(res, 200, { ok: true, entries: WA.auditEntries() }), true;
    const bridge = p.match(/^\/api\/whatsapp\/bridge\/(pair|configure|controls|allowlist|rules|intake)$/);
    if (m === 'POST' && bridge) {
      const body = await readBody(req);
      const fn = { pair: () => WA.pairingPlaceholder(), configure: () => WA.configure(body), controls: () => WA.updateControls(body), allowlist: () => WA.setAllowlist(body), rules: () => WA.setRules(body), intake: () => WA.intake(body) }[bridge[1]];
      return json(res, 200, { ok: true, result: fn() }), true;
    }
    // A known address called with the wrong method is 405, not 404.
    const known = KNOWN_ADMIN_PATHS.has(p) || userMatch || bridge;
    return json(res, known ? 405 : 404, { ok: false, message: known ? 'Method not allowed' : 'Not found' }), true;
  }

  return { handle, audit, flags: () => flags, ready };
}

module.exports = { createAdminRoutes, FLAG_DEFAULTS };
