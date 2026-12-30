'use strict';
// Saves encrypted Google tokens so a sign-in survives server restarts.
// Uses Render Key Value (REDIS_URL) when set, otherwise server memory only.
const memory = new Map();
let clientPromise = null;

function redisClient() {
  if (!process.env.REDIS_URL) return null;
  if (!clientPromise) {
    clientPromise = (async () => {
      const { createClient } = require('redis');
      const reconnectStrategy = (n) => {
        if (n <= 3) return n * 200;
        // Given up: this client stays closed for good (the package sends no 'end' event), so the next use makes a new one.
        clientPromise = null;
        return new Error('Token storage unreachable');
      };
      const client = createClient({ url: process.env.REDIS_URL, socket: { connectTimeout: 5000, reconnectStrategy } });
      client.on('error', (e) => console.error('Token storage error:', e.message));
      await client.connect();
      return client;
    })().catch((e) => { clientPromise = null; throw e; });
  }
  return clientPromise;
}

async function withRedis(fn, fallback) {
  try { const c = await redisClient(); if (c) return await fn(c); }
  catch (e) { console.error('Token storage unavailable, using memory:', e.message); }
  return fallback();
}

const PREFIX = 'jarvis:token:';
module.exports = {
  get: (k) => withRedis((c) => c.get(PREFIX + k), () => memory.get(k) ?? null),
  /**
   * Like get, but when Redis is configured and can't be reached it throws instead of answering from memory.
   * Use it to load data that is later written back whole, so a Redis hiccup is never mistaken for "empty".
   */
  getStrict: async (k) => {
    const c = await redisClient();
    return c ? c.get(PREFIX + k) : memory.get(k) ?? null;
  },
  /** Like set, but when Redis is configured and the write fails it throws instead of keeping it in memory only. */
  setStrict: async (k, v) => {
    const c = await redisClient();
    if (c) await c.set(PREFIX + k, v);
    memory.set(k, v);
  },
  set: (k, v) => withRedis(async (c) => { await c.set(PREFIX + k, v); memory.set(k, v); }, () => { memory.set(k, v); }),
  delete: (k) => withRedis(async (c) => { await c.del(PREFIX + k); memory.delete(k); }, () => { memory.delete(k); })
};
