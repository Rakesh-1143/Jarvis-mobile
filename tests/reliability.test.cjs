const assert = require('node:assert/strict');
const { EventEmitter } = require('node:events');
const R = require('../backend/reliability.js');

(async () => {
  // Keep-alive URL: Render's own URL by default, an override wins, and it can be switched off.
  assert.equal(R.keepAliveUrl({}), '');
  assert.equal(R.keepAliveUrl({ RENDER_EXTERNAL_URL: 'https://kalki.onrender.com/' }), 'https://kalki.onrender.com/api/health');
  assert.equal(R.keepAliveUrl({ RENDER_EXTERNAL_URL: 'https://a.onrender.com', KEEP_ALIVE_URL: 'https://b.example/api/health' }), 'https://b.example/api/health');
  assert.equal(R.keepAliveUrl({ RENDER_EXTERNAL_URL: 'https://a.onrender.com', KEEP_ALIVE: 'off' }), '');

  // Keep-alive pings record success and failure, and never throw.
  const quiet = { warn() {}, log() {}, error() {} };
  const ok = R.startKeepAlive({ url: 'https://x/api/health', intervalMs: 60000, fetchImpl: async () => ({ ok: true, status: 200 }), log: quiet });
  await ok.ping(); ok.stop();
  assert.deepEqual([ok.state.enabled, ok.state.pings, ok.state.failures, ok.state.lastOk], [true, 1, 0, true]);
  const bad = R.startKeepAlive({ url: 'https://x/api/health', intervalMs: 60000, fetchImpl: async () => { throw new Error('down'); }, log: quiet });
  await bad.ping(); bad.stop();
  assert.deepEqual([bad.state.failures, bad.state.lastOk, bad.state.lastError], [1, false, 'down']);
  assert.equal(R.startKeepAlive({ url: '' }).state.enabled, false);

  // Fetch timeout: a request with no signal gets one; a caller's own signal is kept.
  const seen = [];
  globalThis.fetch = async (url, init) => { seen.push(init && init.signal); return { ok: true }; };
  R.installFetchTimeout(1234);
  assert.equal(globalThis.fetch.kalkiTimeoutMs, 1234);
  R.installFetchTimeout(99); // installing twice does not wrap twice
  assert.equal(globalThis.fetch.kalkiTimeoutMs, 1234);
  await fetch('https://a');
  const own = new AbortController().signal;
  await fetch('https://b', { signal: own });
  assert.ok(seen[0] instanceof AbortSignal);
  assert.equal(seen[1], own);
  // A slow request really gives up.
  globalThis.fetch = (url, init) => new Promise((resolve, reject) => init.signal.addEventListener('abort', () => reject(init.signal.reason)));
  R.installFetchTimeout(50);
  const hold = setTimeout(() => {}, 5000); // abort timers don't keep Node running by themselves
  await assert.rejects(fetch('https://slow'), { name: 'TimeoutError' });
  clearTimeout(hold);

  // Process guards: SIGTERM closes the server and exits 0; a crash exits 1; a stray rejection does not exit.
  const proc = new EventEmitter();
  const exits = [];
  const server = { closed: 0, close(cb) { this.closed += 1; setImmediate(cb); } };
  R.installProcessGuards(server, { proc, log: quiet, exit: (c) => exits.push(c), graceMs: 1000 });
  proc.emit('unhandledRejection', new Error('oops'));
  assert.deepEqual(exits, []);
  proc.emit('SIGTERM');
  proc.emit('SIGTERM'); // second signal is ignored
  await new Promise((r) => setImmediate(r));
  assert.deepEqual([server.closed, exits], [1, [0]]);
  const proc2 = new EventEmitter(), exits2 = [];
  R.installProcessGuards({ close(cb) { setImmediate(cb); } }, { proc: proc2, log: quiet, exit: (c) => exits2.push(c) });
  proc2.emit('uncaughtException', new Error('boom'));
  await new Promise((r) => setImmediate(r));
  assert.deepEqual(exits2, [1]);

  const up = R.uptime();
  assert.ok(up.uptimeSeconds >= 0 && !Number.isNaN(Date.parse(up.startedAt)));
  console.log('reliability tests passed');
})().catch((e) => { console.error(e); process.exit(1); });
