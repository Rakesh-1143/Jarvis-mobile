'use strict';
const crypto = require('node:crypto');
const net = require('node:net');
// Slows down guessing of the server token, the personal key and activation keys: after too many wrong tries
// from one address, that address gets "429 Too many tries" for a while, even with the right key.

const onRender = () => Boolean(process.env.RENDER) && process.env.TRUST_PROXY !== '0';

/**
 * The caller's address, for counting wrong keys and requests.
 *
 * On Render (RENDER is set there) every request comes through Cloudflare, which puts the visitor's address in
 * CF-Connecting-IP. The last X-Forwarded-For entry is Cloudflare's own address there, shared by many visitors: counting
 * by it let a stranger's wrong keys lock the owner out. Without that header, or with TRUST_PROXY=1 on another host, the
 * address is the last X-Forwarded-For entry, which the proxy appends, so a client cannot fake it. Without a trusted
 * proxy both headers are ignored, because anyone could send them.
 */
function clientIp(req, trustProxy = process.env.TRUST_PROXY === '1' || onRender(), cloudflare = onRender()) {
  const headers = req.headers || {};
  const visitor = trustProxy && cloudflare ? String(headers['cf-connecting-ip'] || '').trim() : '';
  if (net.isIP(visitor)) return visitor;
  const fwd = trustProxy ? String(headers['x-forwarded-for'] || '').split(',').map((s) => s.trim()).filter(Boolean) : [];
  return fwd.length ? fwd[fwd.length - 1] : (req.socket && req.socket.remoteAddress) || 'unknown';
}

/**
 * The key an address is counted under. IPv4 (also written ::ffff:1.2.3.4) as it is; IPv6 by its /64 network, because one
 * home or server usually holds a whole /64 and could otherwise get a fresh allowance from each of its addresses.
 */
function addressKey(ip) {
  const a = String(ip || 'unknown').trim().toLowerCase().replace(/%.*$/, '');
  const v4 = a.match(/^(?:::ffff:)?(\d{1,3}(?:\.\d{1,3}){3})$/);
  if (v4) return v4[1];
  if (!a.includes(':') || !/^[0-9a-f:.]+$/.test(a)) return a;
  const [head, tail] = a.split('::');
  const left = head ? head.split(':') : [], right = tail ? tail.split(':') : [];
  const groups = a.includes('::') ? [...left, ...Array(Math.max(0, 8 - left.length - right.length)).fill('0'), ...right] : left;
  return `${groups.slice(0, 4).map((g) => (parseInt(g, 16) || 0).toString(16)).join(':')}::/64`;
}

function createAuthGuard({ maxFailures = 10, windowMs = 15 * 60 * 1000, maxTracked = 10000, now = Date.now } = {}) {
  const failures = new Map(); // address key -> { count, since, seen: Set of hashed wrong secrets }
  const counted = new WeakSet(); // one failure per request, however many checks it goes through
  const MAX_SEEN = 64; // distinct wrong secrets remembered per address (only their hashes)

  function entry(key) {
    const e = failures.get(key);
    if (e && now() - e.since > windowMs) { failures.delete(key); return null; }
    return e || null;
  }

  /** True when this address has had too many wrong tries recently. */
  function blocked(req) {
    const e = entry(addressKey(clientIp(req)));
    return Boolean(e && e.count >= maxFailures);
  }

  /**
   * Records one wrong try for this request's address (once per request). When the wrong `secret` is given, the same
   * wrong secret counts only once per window, so an app that keeps sending one stale key can't lock its owner out.
   */
  function fail(req, secret) {
    if (counted.has(req)) return;
    counted.add(req);
    const key = addressKey(clientIp(req));
    const e = entry(key) || { count: 0, since: now(), seen: new Set() };
    if (secret !== undefined && secret !== null && secret !== '') {
      const h = crypto.createHash('sha256').update(String(secret)).digest('hex').slice(0, 32);
      if (e.seen.has(h)) return;
      if (e.seen.size < MAX_SEEN) e.seen.add(h);
    }
    e.count += 1;
    failures.delete(key); failures.set(key, e);
    while (failures.size > maxTracked) failures.delete(failures.keys().next().value);
  }

  return { blocked, fail, clientIp, size: () => failures.size };
}

module.exports = { createAuthGuard, clientIp, addressKey };
