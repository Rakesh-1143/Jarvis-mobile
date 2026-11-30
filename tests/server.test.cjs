// Starts the real backend on a free port and checks the always-on and digest routes end to end.
const assert = require('node:assert/strict');
const { spawn } = require('node:child_process');
const net = require('node:net');
const path = require('node:path');

const TOKEN = 't'.repeat(40);
const freePort = () => new Promise((resolve) => { const s = net.createServer().listen(0, () => { const { port } = s.address(); s.close(() => resolve(port)); }); });

(async () => {
  const port = await freePort();
  const env = { ...process.env, PORT: String(port), JARVIS_API_TOKEN: TOKEN, FETCH_TIMEOUT_MS: '1', KEEP_ALIVE_URL: `http://127.0.0.1:${port}/api/health` };
  for (const k of ['TELEGRAM_BOT_TOKEN', 'TELEGRAM_CHAT_ID', 'WPP_BRIDGE_URL', 'WPP_BRIDGE_TOKEN', 'WPP_SELF_CHAT_ID', 'RENDER_EXTERNAL_URL', 'KEEP_ALIVE']) delete env[k];
  const child = spawn(process.execPath, [path.join(__dirname, '..', 'backend', 'server.js')], { env, stdio: ['ignore', 'pipe', 'pipe'] });
  let log = '';
  child.stdout.on('data', (d) => { log += d; });
  child.stderr.on('data', (d) => { log += d; });
  const exited = new Promise((resolve) => child.on('exit', (code) => resolve(code)));
  try {
    for (let i = 0; i < 50 && !log.includes('listening'); i++) await new Promise((r) => setTimeout(r, 100));
    assert.match(log, /listening on/);
    assert.match(log, /Keep-alive on: pinging own health every 10 min/);
    const base = `http://127.0.0.1:${port}`;

    const health = await (await fetch(`${base}/api/health`)).json();
    assert.equal(health.ok, true);
    assert.match(health.version, /^\d+\.\d+\.\d+$/);
    assert.ok(health.uptimeSeconds >= 0);
    assert.deepEqual([health.keepAlive.enabled, health.keepAlive.intervalMinutes], [true, 10]);

    // Digest routes are locked without the server token.
    const anon = await fetch(`${base}/api/automation/morning-digest`, { method: 'POST', body: '{}' });
    assert.equal(anon.status, 401);
    const auth = { Authorization: `Bearer ${TOKEN}`, 'Content-Type': 'application/json' };
    // Dry run builds the message without sending (providers time out here, so they are listed as unavailable).
    const dry = await (await fetch(`${base}/api/automation/morning-digest`, { method: 'POST', headers: auth, body: JSON.stringify({ dryRun: true, city: 'Hyderabad' }) })).json();
    assert.deepEqual([dry.ok, dry.sent, dry.digest.city], [true, false, 'Hyderabad']);
    assert.match(dry.digest.text, /KALKI morning digest/);
    // A real run with no Telegram/WhatsApp set up says so clearly and sends nothing.
    const none = await fetch(`${base}/api/automation/daily-ai-launch`, { method: 'POST', headers: auth, body: '{}' });
    assert.equal(none.status, 503);
    assert.match((await none.json()).message, /TELEGRAM_BOT_TOKEN/);
    // A strange city name is ignored rather than passed on.
    const odd = await (await fetch(`${base}/api/automation/morning-digest`, { method: 'POST', headers: auth, body: JSON.stringify({ dryRun: true, city: '<script>' }) })).json();
    assert.equal(odd.digest.city, 'Hyderabad');
    // Bad JSON is a 400, and the server keeps running.
    assert.equal((await fetch(`${base}/api/command`, { method: 'POST', body: '{bad' })).status, 400);
    assert.equal((await fetch(`${base}/api/health`)).status, 200);

    // Deploys send SIGTERM: the server exits cleanly (code 0).
    child.kill('SIGTERM');
    assert.equal(await exited, 0);
    assert.match(log, /SIGTERM received/);
    console.log('server tests passed');
  } catch (e) {
    child.kill('SIGKILL');
    console.error(log);
    throw e;
  }
})().catch((e) => { console.error(e); process.exit(1); });
