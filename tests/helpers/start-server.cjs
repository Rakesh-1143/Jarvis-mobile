// Starts backend/server.js on a free port with test settings. Returns { base, token, log(), stop() }.
const { spawn } = require('node:child_process');
const net = require('node:net');
const path = require('node:path');

const freePort = () => new Promise((resolve) => { const s = net.createServer().listen(0, () => { const { port } = s.address(); s.close(() => resolve(port)); }); });

async function startServer(extraEnv = {}) {
  const port = await freePort();
  const token = 't'.repeat(40);
  // FETCH_TIMEOUT_MS=1: outside providers time out at once, so tests never use the real internet.
  const env = { ...process.env, PORT: String(port), JARVIS_API_TOKEN: token, FETCH_TIMEOUT_MS: '1', KEEP_ALIVE_URL: `http://127.0.0.1:${port}/api/health`, ...extraEnv };
  for (const k of ['TELEGRAM_BOT_TOKEN', 'TELEGRAM_CHAT_ID', 'WPP_BRIDGE_URL', 'WPP_BRIDGE_TOKEN', 'WPP_SELF_CHAT_ID', 'RENDER_EXTERNAL_URL', 'KEEP_ALIVE', 'REDIS_URL']) if (!(k in extraEnv)) delete env[k];
  const child = spawn(process.execPath, [path.join(__dirname, '..', '..', 'backend', 'server.js')], { env, stdio: ['ignore', 'pipe', 'pipe'] });
  let log = '';
  child.stdout.on('data', (d) => { log += d; });
  child.stderr.on('data', (d) => { log += d; });
  const exited = new Promise((resolve) => child.on('exit', (code) => resolve(code)));
  for (let i = 0; i < 50 && !log.includes('Keep-alive'); i++) await new Promise((r) => setTimeout(r, 100));
  if (!log.includes('listening on')) { child.kill('SIGKILL'); throw new Error(`server did not start:\n${log}`); }
  return { base: `http://127.0.0.1:${port}`, token, child, exited, log: () => log, stop: () => { child.kill('SIGKILL'); return exited; } };
}

module.exports = { startServer };
