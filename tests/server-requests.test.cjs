'use strict';
// Bad requests get a 400 (never a 500 or an internal message), connector status is truthful, and commands that
// used to say "provider not connected" now do something. Real server; outside providers time out at once.
const assert = require('node:assert/strict');
const http = require('node:http');
const { startServer } = require('./helpers/start-server.cjs');

const KEY = 'k'.repeat(32);

(async () => {
  const srv = await startServer({ JARVIS_PERSONAL_KEY: KEY, YOUTUBE_API_KEY: 'y', TAVILY_API_KEY: 't', SLACK_CLIENT_ID: 's', SLACK_CLIENT_SECRET: 's' });
  const { base, token } = srv;
  const post = (path, body, headers = {}) => fetch(`${base}${path}`, { method: 'POST', headers: { 'Content-Type': 'application/json', ...headers }, body: typeof body === 'string' ? body : JSON.stringify(body) });
  const command = async (text, headers) => (await (await post('/api/command', { text }, headers)).json()).result;
  try {
    // 1. Bad bodies are 400 with a plain message.
    for (const body of ['null', '[]', '42', '"text"']) {
      const r = await post('/api/command', body);
      assert.equal(r.status, 400, body);
      assert.doesNotMatch((await r.json()).message, /Cannot read|properties/);
    }
    assert.equal((await post('/api/command', { text: '' })).status, 400);
    assert.equal((await post('/api/command', {})).status, 400);
    assert.equal((await post('/api/interaction/analyze', 'null')).status, 400);
    assert.equal((await post('/api/intelligence/plan', '[1]')).status, 400);
    // A Telugu letter split across two network packets stays whole.
    const said = 'నమస్కారం హైదరాబాద్', bytes = Buffer.from(JSON.stringify({ messages: [{ type: 'user', text: said }] }));
    const answer = await new Promise((resolve, reject) => {
      const r = http.request(`${base}/api/interaction/analyze`, { method: 'POST', headers: { 'Content-Type': 'application/json', 'Content-Length': bytes.length } },
        (res) => { let s = ''; res.setEncoding('utf8'); res.on('data', (d) => { s += d; }); res.on('end', () => resolve(JSON.parse(s))); });
      r.on('error', reject);
      const cut = bytes.indexOf(Buffer.from('మ')) + 1; // inside a three-byte letter
      r.write(bytes.subarray(0, cut));
      setTimeout(() => r.end(bytes.subarray(cut)), 60);
    });
    assert.equal(answer.signals.lastUserText, said);
    // A too-large body is 413 on the interaction routes too (they used to answer 400).
    assert.equal((await post('/api/interaction/analyze', JSON.stringify({ text: 'x'.repeat(300000) }))).status, 413);
    assert.equal((await fetch(`${base}/api/health`)).status, 200);

    // 2. Health and connector status tell the truth.
    assert.equal((await (await fetch(`${base}/api/health`)).json()).googleOAuth, false);
    const status = (await (await fetch(`${base}/api/connectors/status`)).json()).providers;
    for (const name of ['youtube', 'webSearch', 'outlook', 'slack']) {
      assert.equal(status[name].status, 'not_connected', name);
      assert.equal(status[name].reason, 'not_implemented', name);
    }
    assert.deepEqual(status.gmail, { status: 'not_connected', lastVerifiedAt: null });
    const yt = await (await fetch(`${base}/api/connectors/youtube/verify`)).json();
    assert.deepEqual([yt.status, yt.available], ['not_connected', false]);
    const gmail = await (await fetch(`${base}/api/connectors/gmail/verify`)).json();
    assert.deepEqual([gmail.status, gmail.lastVerifiedAt], ['not_connected', null]);

    // 3. Everyday tools: an unparsed currency or an unknown city goes to the AI; huge password lengths are clamped.
    const rate = await command('what is the exchange rate');
    assert.deepEqual([rate.tool, rate.executed, rate.needsAI], ['currency', false, true]);
    const where = await command('what time is it in Atlantis');
    assert.deepEqual([where.executed, where.needsAI], [false, true]);
    assert.match((await command('what time is it in Tokyo')).message, /Asia\/Tokyo/);
    const pwd = await command(`generate password ${'1'.repeat(200)}`);
    assert.equal(pwd.message.match(/: (\S+)$/)[1].length, 20);
    // Ordinary questions are not answered by a tool.
    for (const text of ['how much time does it take to boil an egg', 'tell me a funny story about a dog']) assert.equal((await command(text)).tool, undefined, text);

    // 4. Places, travel and prices open a results page.
    const places = await command('find restaurants near me');
    assert.deepEqual([places.executed, places.url], [true, 'https://www.google.com/maps/search/?api=1&query=restaurants%20near%20me']);
    assert.match((await command('search flights to goa')).url, /^https:\/\/www\.google\.com\/travel\/flights\?q=flights%20to%20goa$/);
    assert.match((await command('compare prices of iphone 16')).url, /^https:\/\/www\.google\.com\/search\?tbm=shop&q=prices%20of%20iphone%2016$/);
    // A question that only sounds like a place still goes to the AI.
    assert.equal((await command('tell me a good place to visit in Goa')).executed, false);

    // 5. Reports: AI launches are awaited and spoken; YouTube analytics is recognised.
    const ai = await command('show latest AI launches');
    assert.equal(ai.executed, true);
    assert.ok(Array.isArray(ai.report.items));
    assert.match(ai.message, /AI launch/);
    const ytReport = await command('show youtube analytics');
    assert.equal(ytReport.skill, 'youtubeAnalytics');
    assert.match(ytReport.message, /YouTube|upload/);

    // 6. "check email" is an explicit action; Google not connected, so it says what's missing.
    const check = await command('check email', { 'X-Jarvis-Key': KEY });
    assert.notEqual(check.explicitOnly, true);
    // 7. Day Organizer without Google keeps the setup message.
    assert.match((await command('organize my day', { 'X-Jarvis-Key': KEY })).message, /Calendar/);
    console.log('server request tests passed');
  } catch (e) {
    console.error(srv.log());
    throw e;
  } finally {
    await srv.stop();
  }
})().catch((e) => { console.error(e); process.exit(1); });
