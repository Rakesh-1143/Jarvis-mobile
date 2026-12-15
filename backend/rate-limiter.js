'use strict';
// Per-address request limit for the routes that do real work for anyone (commands, interaction analysis, plan preview,
// YouTube analytics), so one caller can't keep the free server busy. Sliding window: an address may make `limit`
// requests in any `windowMs`; the next one gets 429 until its oldest request leaves the window.
// The address comes from the same clientIp() as the wrong-key guard (auth-guard.js), with the same proxy rules.
const { clientIp } = require('./auth-guard');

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

function createRateLimiter({ limit = 30, windowMs = 60 * 1000, maxTracked = 10000, now = Date.now, ipOf = clientIp } = {}) {
  const hits = new Map(); // key -> sorted request times (ms) inside the window, at most `limit` of them
  let calls = 0;

  function recent(key, t) {
    const list = hits.get(key);
    if (!list) return null;
    let i = 0;
    while (i < list.length && t - list[i] >= windowMs) i += 1;
    if (i) list.splice(0, i);
    if (!list.length) { hits.delete(key); return null; }
    return list;
  }

  /** Drops addresses with nothing left in the window; then, if still too many, the least recently seen ones. */
  function sweep(t) {
    for (const key of [...hits.keys()]) recent(key, t);
    while (hits.size > maxTracked) hits.delete(hits.keys().next().value);
  }

  /**
   * Counts one request from this request's address in `group` (each group has its own allowance).
   * Returns { allowed: true } or { allowed: false, retryAfterSeconds }. A refused request is not counted.
   */
  function take(req, group = 'default') {
    const t = now();
    const key = `${group}|${addressKey(ipOf(req))}`;
    calls += 1;
    if (calls % 500 === 0) sweep(t);
    const list = recent(key, t) || [];
    if (list.length >= limit) {
      return { allowed: false, retryAfterSeconds: Math.max(1, Math.ceil((list[0] + windowMs - t) / 1000)) };
    }
    list.push(t);
    hits.delete(key); hits.set(key, list); // most recently seen last, so eviction drops the stalest address
    // Over the cap: drop the least recently seen address. A full sweep here would cost a pass over every address on
    // each request from a new address, which is exactly what a caller with many addresses sends.
    while (hits.size > maxTracked) hits.delete(hits.keys().next().value);
    return { allowed: true };
  }

  return { take, size: () => hits.size, limit, windowMs };
}

// 60 a minute per route group: one a second on average, far above what a person types or says, and each request is
// cheap once commands are capped at 1000 characters. Set RATE_LIMIT_PER_MINUTE to change it.
const DEFAULT_LIMIT = 60;
/** The limit from RATE_LIMIT_PER_MINUTE (1 to 1000), or DEFAULT_LIMIT. */
function limitFromEnv(value = process.env.RATE_LIMIT_PER_MINUTE) {
  const n = Number(value);
  return Number.isInteger(n) && n >= 1 && n <= 1000 ? n : DEFAULT_LIMIT;
}

module.exports = { createRateLimiter, limitFromEnv, addressKey, DEFAULT_LIMIT };
