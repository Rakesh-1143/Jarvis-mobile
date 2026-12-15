'use strict';
const crypto = require('node:crypto');
// Slows down guessing of the server token, the personal key and activation keys: after too many wrong tries
// from one address, that address gets "429 Too many tries" for a while, even with the right key.

/**
 * The caller's address. Behind Render's proxy (RENDER is set there, or TRUST_PROXY=1) the real address is the last
 * X-Forwarded-For entry, which the proxy appends, so a client cannot fake it. Without a trusted proxy the header is
 * ignored, because anyone could send it.
 */
function clientIp(req, trustProxy = Boolean(process.env.TRUST_PROXY === '1' || (process.env.RENDER && process.env.TRUST_PROXY !== '0'))) {
  const fwd = trustProxy ? String((req.headers && req.headers['x-forwarded-for']) || '').split(',').map((s) => s.trim()).filter(Boolean) : [];
  return fwd.length ? fwd[fwd.length - 1] : (req.socket && req.socket.remoteAddress) || 'unknown';
}

function createAuthGuard({ maxFailures = 10, windowMs = 15 * 60 * 1000, maxTracked = 10000, now = Date.now } = {}) {
  const failures = new Map(); // ip -> { count, since, seen: Set of hashed wrong secrets }
  const counted = new WeakSet(); // one failure per request, however many checks it goes through
  const MAX_SEEN = 64; // distinct wrong secrets remembered per address (only their hashes)

  function entry(ip) {
    const e = failures.get(ip);
    if (e && now() - e.since > windowMs) { failures.delete(ip); return null; }
    return e || null;
  }

  /** True when this address has had too many wrong tries recently. */
  function blocked(req) {
    const e = entry(clientIp(req));
    return Boolean(e && e.count >= maxFailures);
  }

  /**
   * Records one wrong try for this request's address (once per request). When the wrong `secret` is given, the same
   * wrong secret counts only once per window, so an app that keeps sending one stale key can't lock its owner out.
   */
  function fail(req, secret) {
    if (counted.has(req)) return;
    counted.add(req);
    const ip = clientIp(req);
    const e = entry(ip) || { count: 0, since: now(), seen: new Set() };
    if (secret !== undefined && secret !== null && secret !== '') {
      const h = crypto.createHash('sha256').update(String(secret)).digest('hex').slice(0, 32);
      if (e.seen.has(h)) return;
      if (e.seen.size < MAX_SEEN) e.seen.add(h);
    }
    e.count += 1;
    failures.delete(ip); failures.set(ip, e);
    while (failures.size > maxTracked) failures.delete(failures.keys().next().value);
  }

  return { blocked, fail, clientIp, size: () => failures.size };
}

module.exports = { createAuthGuard, clientIp };
