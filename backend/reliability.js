'use strict';
// Keeps the KALKI backend answering 24/7.
//
// 1. Fetch timeout: every outbound request (weather, news, Telegram, Google...) gives up after
//    FETCH_TIMEOUT_MS (default 10 s), so one slow provider can never hang a command forever.
// 2. Keep-alive: Render's free plan puts a web service to sleep after 15 minutes without requests,
//    and the first request after that waits up to a minute. While the server runs it calls its own
//    public /api/health every 10 minutes, so it never goes idle long enough to sleep. Render sets
//    RENDER_EXTERNAL_URL automatically; KEEP_ALIVE_URL overrides it; KEEP_ALIVE=off turns it off.
//    (The keep-alive GitHub workflow is the second line: it wakes the server if it ever sleeps.)
// 3. Process guards: a stray promise error is logged instead of killing the server; a real crash
//    exits cleanly so Render starts a fresh copy; on deploy (SIGTERM) open requests finish first.

const DEFAULT_FETCH_TIMEOUT_MS = 10000;
const KEEP_ALIVE_MS = 10 * 60 * 1000;
const startedAt = new Date();

function installFetchTimeout(ms = Number(process.env.FETCH_TIMEOUT_MS) || DEFAULT_FETCH_TIMEOUT_MS) {
  const original = globalThis.fetch;
  if (typeof original !== 'function' || original.kalkiTimeoutMs) return original;
  const wrapped = (input, init) => {
    if (init && init.signal) return original(input, init);
    return original(input, { ...(init || {}), signal: AbortSignal.timeout(ms) });
  };
  wrapped.kalkiTimeoutMs = ms;
  globalThis.fetch = wrapped;
  return wrapped;
}

function keepAliveUrl(env = process.env) {
  if (/^(?:off|false|0|no)$/i.test(String(env.KEEP_ALIVE || ''))) return '';
  if (env.KEEP_ALIVE_URL) return String(env.KEEP_ALIVE_URL).trim();
  if (env.RENDER_EXTERNAL_URL) return `${String(env.RENDER_EXTERNAL_URL).trim().replace(/\/+$/, '')}/api/health`;
  return '';
}

/** Pings `url` every `intervalMs`. Never throws; the timer does not keep the process alive on shutdown. */
function startKeepAlive({ url = keepAliveUrl(), intervalMs = KEEP_ALIVE_MS, fetchImpl, log = console } = {}) {
  const state = { enabled: Boolean(url), intervalMinutes: Math.round(intervalMs / 60000), pings: 0, failures: 0, lastPingAt: null, lastOk: null, lastError: null };
  if (!url) return { state, ping: async () => state, stop() {} };
  const ping = async () => {
    state.lastPingAt = new Date().toISOString();
    try {
      const r = await (fetchImpl || globalThis.fetch)(url, { headers: { 'user-agent': 'kalki-keep-alive' }, signal: AbortSignal.timeout(30000) });
      state.pings += 1;
      state.lastOk = r.ok;
      state.lastError = r.ok ? null : `HTTP ${r.status}`;
      if (!r.ok) state.failures += 1;
    } catch (error) {
      state.pings += 1;
      state.failures += 1;
      state.lastOk = false;
      state.lastError = error && error.name === 'TimeoutError' ? 'timed out' : String((error && error.message) || error);
      log.warn(`keep-alive ping failed: ${state.lastError}`);
    }
    return state;
  };
  const timer = setInterval(ping, intervalMs);
  if (timer.unref) timer.unref();
  return { state, ping, stop() { clearInterval(timer); } };
}

/** Sensible HTTP server timeouts behind Render's proxy (its idle keep-alive is 60 s). */
function tuneServer(server) {
  server.keepAliveTimeout = 65000;
  server.headersTimeout = 66000;
  server.requestTimeout = 60000;
  return server;
}

function installProcessGuards(server, { log = console, exit = (code) => process.exit(code), graceMs = 10000, onStop = () => {}, proc = process } = {}) {
  let closing = false;
  const shutdown = (why, code) => {
    if (closing) return;
    closing = true;
    log.log(`${why}: finishing open requests, then exiting.`);
    // onStop may return a promise (for example saving pending changes); exit waits for it, up to graceMs.
    const stopped = Promise.resolve().then(onStop).catch((e) => log.error('Shutdown step failed (still stopping):', e && e.message));
    const force = setTimeout(() => exit(code), graceMs);
    if (force.unref) force.unref();
    server.close(() => { stopped.then(() => { clearTimeout(force); exit(code); }); });
    if (typeof server.closeIdleConnections === 'function') server.closeIdleConnections();
  };
  proc.on('SIGTERM', () => shutdown('SIGTERM received', 0));
  proc.on('SIGINT', () => shutdown('SIGINT received', 0));
  proc.on('unhandledRejection', (reason) => log.error('Unhandled promise rejection (server keeps running):', reason));
  proc.on('uncaughtException', (error) => { log.error('Uncaught exception; restarting cleanly:', error); shutdown('Crash', 1); });
  return { shutdown, isClosing: () => closing };
}

function uptime(now = Date.now()) {
  return { startedAt: startedAt.toISOString(), uptimeSeconds: Math.round((now - startedAt.getTime()) / 1000) };
}

module.exports = { DEFAULT_FETCH_TIMEOUT_MS, KEEP_ALIVE_MS, installFetchTimeout, keepAliveUrl, startKeepAlive, tuneServer, installProcessGuards, uptime };
