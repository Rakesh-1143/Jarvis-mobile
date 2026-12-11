'use strict';
// Round 7 (server): weather finds the place in "Delhi weather" and "weather mumbai", a timer adds up every part of its
// length and asks "For how long?" when none is given, and "time in X" knows every city Intl knows plus Indian states.
const assert = require('node:assert/strict');
const T = require('../backend/everyday-tools');
const W = require('../backend/weather-tool');

(async () => {
  // C1. Weather: the place before or after "weather" when there is no "in/at/for".
  const place = {
    'Delhi weather': 'Delhi', 'weather mumbai': 'mumbai', 'Delhi weather today': 'Delhi', 'weather mumbai today': 'mumbai',
    "tomorrow's weather hyderabad": 'hyderabad', 'New York weather forecast': 'New York', 'show me london weather please': 'london',
    'what’s today’s weather in pune': 'pune', 'hyderabad weather report tomorrow': 'hyderabad', 'mumbai temperature': 'mumbai',
    'how is the weather in São Paulo': 'São Paulo', 'weather in delhi tomorrow': 'delhi', 'weather for tomorrow in new york': 'new york',
    // No place said: the page's city or the default is used.
    'what is the weather like today': '', "what's the weather": '', 'weather tomorrow': '', 'weather forecast for tomorrow': '',
    'current weather': '', 'how’s the weather': '', 'weather update': '', 'weather at night': '', weather: '', 'weather 2 days': ''
  };
  for (const [said, want] of Object.entries(place)) assert.equal(W.weatherPlace(said), want, said);
  // Review fix: words about the weather itself are not a place ("why" is a town in Arizona, "nice" a city in France).
  for (const said of ['why is the weather so bad', 'is the weather nice', 'I love this weather', 'how is the weather looking',
    'bad weather today', 'weather app', 'my city weather', 'my area weather', 'whatsapp mom weather'])
    assert.equal(W.weatherPlace(said), '', said);
  assert.equal(W.weatherPlace("what is delhi's weather"), 'delhi');
  // End to end with a stand-in provider: "Delhi weather" asks the geocoder for Delhi, not the default city.
  const asked = [];
  const fakeFetch = async (url) => {
    asked.push(url);
    if (url.includes('geocoding-api')) return { ok: true, json: async () => ({ results: [{ name: 'Delhi', country: 'India', latitude: 28.6, longitude: 77.2 }] }) };
    return { ok: true, json: async () => ({ current: { temperature_2m: 31.4, relative_humidity_2m: 40, weather_code: 0, wind_speed_10m: 9 } }) };
  };
  const delhi = await W.weatherAnswer('Delhi weather', { city: 'Hyderabad' }, fakeFetch);
  assert.match(asked[0], /name=Delhi&/);
  assert.match(delhi.message, /^Weather in Delhi, India: 31°C/);
  asked.length = 0;
  await W.weatherAnswer("what's the weather like today", { city: 'Chennai' }, fakeFetch);
  assert.match(asked[0], /name=Chennai&/, 'no place said: the page city is still used');

  // C2. Timer: every number-unit pair is added; spoken lengths work; no length asks instead of starting a timer.
  const secs = {
    'set a timer for 1 hour 30 minutes': 5400, 'timer 1h30m': 5400, 'timer for 2 hrs 15 mins': 8100, 'timer 2 mins 10 secs': 130,
    'timer for half an hour': 1800, 'timer for an hour': 3600, 'a minute timer': 60, 'timer for an hour and a half': 5400,
    'timer for 1.5 hours': 5400, 'timer for 2 hours and a half': 9000, 'timer for 5 minutes': 300, 'timer for 30 seconds': 30,
    'timer for 45 s': 45, 'countdown 10m': 600, 'timer for a quarter of an hour': 900
  };
  for (const [said, want] of Object.entries(secs)) {
    assert.equal(T.secondsFrom(said), want, said);
    const r = T.runLocalTool('timer', said);
    assert.equal(r.executed, true, said);
    assert.equal(r.seconds, want, said);
  }
  assert.match(T.runLocalTool('timer', 'set a timer for 1 hour 30 minutes').message, /^Timer started for 1 hour 30 minutes\./);
  assert.match(T.runLocalTool('timer', 'timer 2 mins 10 secs').message, /^Timer started for 2 minutes 10 seconds\./);
  assert.match(T.runLocalTool('timer', 'set a timer for 5 minutes').message, /^Timer started for 5 minute\(s\)\./, 'unchanged wording');
  for (const said of ['set a timer', 'start a timer', 'timer for 90', 'start the countdown']) {
    assert.equal(T.secondsFrom(said), null, said);
    const r = T.runLocalTool('timer', said);
    assert.deepEqual([r.executed, r.message, r.seconds, r.notify], [false, 'For how long?', undefined, undefined], said);
  }
  assert.match(T.runLocalTool('timer', 'set a timer', { language: 'te' }).message, /For how long\?/);
  const tooLong = T.runLocalTool('timer', 'timer for 25 hours');
  assert.deepEqual([tooLong.executed, tooLong.message], [false, 'Timers can be at most 24 hours.']);
  assert.equal(T.runLocalTool('timer', 'timer for 24 hours').seconds, 86400);

  // C3. Time: any city Intl knows, and Indian states and union territories.
  const at = new Date('2026-06-01T12:00:00Z');
  const zones = {
    'time in lisbon': 'Europe/Lisbon', 'what time is it in Reykjavik': 'Atlantic/Reykjavik', 'time in buenos aires': 'America/Buenos_Aires',
    'time in kerala': 'Asia/Kolkata', 'what time is it in Goa': 'Asia/Kolkata', 'time in punjab now': 'Asia/Kolkata',
    'time in tamil nadu': 'Asia/Kolkata', 'time in jammu and kashmir': 'Asia/Kolkata', 'time in puducherry': 'Asia/Kolkata',
    'time in london': 'Europe/London', 'time in new york': 'America/New_York'
  };
  for (const [said, zone] of Object.entries(zones)) {
    const r = T.timeAnswer(said, at);
    assert.equal(r.executed, true, said);
    assert.equal(r.timeZone, zone, said);
  }
  assert.match(T.timeAnswer('time in lisbon', at).message, /^Time in Lisbon: .*1:00 pm \(Europe\/Lisbon\)\.$/i);
  assert.match(T.timeAnswer('time in kerala', at).message, /^Time in Kerala: .*5:30 pm \(Asia\/Kolkata\)\.$/i);
  assert.equal(T.zoneForPlace('LISBON'), 'Europe/Lisbon', 'case does not matter');
  assert.equal(T.zoneForPlace('los_angeles'), 'America/Los_Angeles', 'underscores and spaces are the same');
  // Review fix: zone "cities" that are everyday words are not places.
  for (const word of ['christmas', 'easter', 'center', 'wake', 'midway', 'reunion']) assert.equal(T.zoneForPlace(word), null, word);
  assert.equal(T.timeAnswer('what time is mass at christmas', at).executed, false);
  const unknown = T.timeAnswer('time in Atlantis', at);
  assert.deepEqual([unknown.executed, unknown.needsAI], [false, true]);
  assert.match(unknown.message, /Try a big city, for example: time in London\./);

  console.log('round 7 server tools tests passed');
})().catch((error) => { console.error(error); process.exit(1); });
