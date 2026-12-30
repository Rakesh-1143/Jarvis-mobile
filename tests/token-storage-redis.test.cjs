'use strict';
// The real redis package against a tiny stand-in server: sign-ins are saved and read back, and after a break longer than
// the package's own retries the next use connects again instead of keeping everything in memory until a restart.
const assert = require('node:assert/strict');
const net = require('node:net');

const data = new Map();
const sockets = new Set();
const bulk = (v) => (v === undefined ? '$-1\r\n' : `$${Buffer.byteLength(v)}\r\n${v}\r\n`);
const answers = {
  HELLO: () => '%1\r\n$5\r\nproto\r\n:3\r\n',
  SET: (k, v) => { data.set(k, v); return '+OK\r\n'; },
  GET: (k) => bulk(data.get(k)),
  DEL: (k) => `:${data.delete(k) ? 1 : 0}\r\n`
};

/** Answers every complete request in text (each word comes as "$length", then the word) and returns what is left over. */
function answer(text, socket) {
  for (;;) {
    const count = /^\*(\d+)\r\n/.exec(text);
    if (!count) return text;
    let rest = text.slice(count[0].length);
    const words = [];
    while (words.length < Number(count[1])) {
      const size = /^\$(\d+)\r\n/.exec(rest);
      const end = size ? size[0].length + Number(size[1]) : 0;
      if (!size || rest.length < end + 2) return text;
      words.push(rest.slice(size[0].length, end));
      rest = rest.slice(end + 2);
    }
    text = rest;
    const reply = answers[words[0].toUpperCase()];
    socket.write(reply ? reply(...words.slice(1)) : '-ERR unknown command\r\n');
  }
}

function start(port) {
  const server = net.createServer((socket) => {
    let left = '';
    sockets.add(socket);
    socket.on('data', (d) => { left = answer(left + d, socket); });
    socket.on('close', () => sockets.delete(socket));
  });
  return new Promise((done) => server.listen(port, '127.0.0.1', () => done(server)));
}
const stop = (server) => new Promise((done) => { server.close(done); for (const s of sockets) s.destroy(); });
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

(async () => {
  let server = await start(0);
  const { port } = server.address();
  process.env.REDIS_URL = `redis://127.0.0.1:${port}`;
  const logged = [];
  const quiet = console.error; console.error = (...a) => logged.push(a.join(' '));
  try {
    const store = require('../backend/token-storage');
    await store.set('google', 'token 1');
    assert.equal(data.get('jarvis:token:google'), 'token 1', 'saved in Redis, under the name the live server already uses');
    assert.equal(await store.get('google'), 'token 1');
    assert.equal(await store.getStrict('nobody'), null);
    await store.set('old', 'x');
    await store.delete('old');
    assert.equal(data.has('jarvis:token:old'), false);
    assert.deepEqual(logged, []);

    // Redis is away for longer than the package keeps trying (0.2 + 0.4 + 0.6 seconds).
    await stop(server);
    await wait(1800);
    assert.equal(await store.get('google'), 'token 1', 'answered from memory meanwhile');
    await assert.rejects(store.setStrict('google', 'token 2'), 'a save that must not be lost says so');

    // It is back, and used again without a restart.
    server = await start(port);
    await store.setStrict('google', 'token 3');
    assert.equal(data.get('jarvis:token:google'), 'token 3');
    assert.equal(await store.getStrict('google'), 'token 3');
  } finally { console.error = quiet; }
  console.log('token storage with the redis package: passed');
  process.exit(0); // the open connection would keep the test running
})().catch((e) => { console.error(e); process.exit(1); });
