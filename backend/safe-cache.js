'use strict';
// Short-lived memory cache for live lookups whose answer does not change minute to minute, so a repeated
// question answers instantly. Only the tools in SAFE_TTL_MS are ever cached. Weather, Bitcoin, news,
// email, calendar and anything personal are never cached, so they are always fresh.
const SAFE_TTL_MS = Object.freeze({
  meaning: 24 * 60 * 60 * 1000, // A dictionary definition.
  wikipedia: 60 * 60 * 1000,    // A Wikipedia summary.
  currency: 10 * 60 * 1000      // Frankfurter publishes reference rates once a working day.
});

function createSafeCache({ maxEntries = 500, now = Date.now, ttl = SAFE_TTL_MS } = {}) {
  const entries = new Map(); // key -> { value, expires }, oldest first.
  const inFlight = new Map(); // key -> promise, so identical questions asked together cost one request.

  const keyFor = (tool, text) => `${tool}\u0000${String(text || '').trim().toLowerCase().replace(/\s+/g, ' ')}`;
  const cacheable = (tool) => Object.prototype.hasOwnProperty.call(ttl, tool);

  function get(key) {
    const hit = entries.get(key);
    if (!hit) return undefined;
    if (hit.expires <= now()) { entries.delete(key); return undefined; }
    entries.delete(key); entries.set(key, hit); // Most recently used goes to the end.
    return hit.value;
  }

  function set(key, value, ms) {
    entries.delete(key);
    entries.set(key, { value, expires: now() + ms });
    while (entries.size > maxEntries) entries.delete(entries.keys().next().value);
  }

  /**
   * Returns load()'s result, from the cache when the tool is safe to cache and a fresh answer is stored.
   * Only successful answers ({ executed: true }) are stored; failures are retried next time.
   */
  async function wrap(tool, text, load) {
    if (!cacheable(tool)) return load();
    const key = keyFor(tool, text);
    const hit = get(key);
    if (hit) return structuredClone(hit);
    if (inFlight.has(key)) return structuredClone(await inFlight.get(key));
    const pending = Promise.resolve().then(load);
    inFlight.set(key, pending);
    try {
      const value = await pending;
      if (value && value.executed === true) set(key, structuredClone(value), ttl[tool]);
      return value;
    } finally {
      inFlight.delete(key);
    }
  }

  return { wrap, cacheable, size: () => entries.size, clear: () => { entries.clear(); inFlight.clear(); } };
}

module.exports = { createSafeCache, SAFE_TTL_MS };
