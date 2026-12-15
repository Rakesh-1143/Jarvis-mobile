// Run: node tests/automation.test.cjs
const assert = require("node:assert");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");

const store = []; const calls = [];
const JarvisAutomation = {
  addReminder(id, text, at, repeat) { store.push({ id, text, at, repeat }); return JSON.stringify({ ok: true, exact: true }); },
  listReminders() { return JSON.stringify(store); },
  removeReminder(id) { const i = store.findIndex((r) => r.id === id); if (i >= 0) store.splice(i, 1); return i >= 0; },
  removeAllReminders() { const n = store.length; store.length = 0; return n; },
  setAlarm(h, m) { calls.push(["alarm", h, m]); return true; },
  setTimer(s) { calls.push(["timer", s]); return true; },
  flashlight(on) { calls.push(["torch", on]); return true; },
  openPanel(p) { calls.push(["panel", p]); return true; },
};
const window = { JarvisAutomation, dispatchEvent() {}, CustomEvent: class {} };
const ctx = vm.createContext({ window, console, Date, Math, JSON, setTimeout, clearTimeout, localStorage: { getItem: () => null, setItem() {} }, CustomEvent: class {} });
for (const f of ["frontend/vendor/chrono.min.js", "frontend/automation.js"]) vm.runInContext(fs.readFileSync(path.join(__dirname, "..", f), "utf8").replace("var chrono=", "window.chrono="), ctx, { filename: f });
const A = window.kalkiAutomation;
const say = (t) => A.handle(t);

let r = say("remind me to drink water in 10 minutes");
assert.match(r, /drink water/); assert.equal(store.length, 1); assert.equal(store[0].text, "drink water"); assert.equal(store[0].repeat, "none");
assert.ok(Math.abs(store[0].at - (Date.now() + 600000)) < 5000);

r = say("Hey Kalki, every day at 7 am remind me to exercise");
assert.match(r, /Every day/); assert.equal(store[1].text, "exercise"); assert.equal(store[1].repeat, "daily");
assert.equal(new Date(store[1].at).getHours(), 7);

say("remind me tomorrow at 8 pm to pay the electricity bill");
assert.equal(store[2].text, "pay the electricity bill"); assert.equal(new Date(store[2].at).getHours(), 20);

assert.match(say("remind me"), /When should I remind you/);
// The list is in time order, so where "drink water" sits depends on the clock (just before 7 am the daily one comes first).
const listed = say("show my reminders").match(/(\d)\. drink water/); assert.ok(listed);
assert.match(say("delete reminder " + listed[1]), /drink water/); assert.equal(store.length, 2);
// "Delete all" and "stop" never remove anything without a yes.
assert.match(say("stop reminders"), /Nothing was deleted/); assert.equal(store.length, 2);
assert.match(say("stop reminder 1"), /Nothing was deleted/); assert.equal(store.length, 2);
assert.match(say("delete all reminders"), /Delete all 2 reminders\?/); assert.equal(store.length, 2);
assert.match(say("no"), /kept/); assert.equal(store.length, 2);
assert.equal(say("yes"), null); assert.equal(store.length, 2); // A yes with nothing pending does nothing.
say("clear my reminders"); assert.equal(say("tell me a joke"), null); assert.equal(store.length, 2); // Anything else cancels.
assert.equal(say("yes"), null); assert.equal(store.length, 2);
say("delete all reminders"); assert.match(say("stop reminders"), /kept/); assert.equal(store.length, 2);
// A long message in between (over 300 characters) also cancels: a later "yes" deletes nothing.
say("delete all reminders"); assert.equal(say("x ".repeat(200)), null); assert.equal(say("yes"), null); assert.equal(store.length, 2);
assert.match(say("delete all reminders"), /Delete all 2/);
assert.match(say("Yes."), /Deleted 2/); assert.equal(store.length, 0);
assert.match(say("delete all reminders"), /no reminders/);

assert.match(say("set alarm for 6:30 am"), /Alarm set/); assert.deepEqual(calls.at(-1), ["alarm", 6, 30]);
assert.match(say("wake me up at 5 pm"), /Alarm set/); assert.deepEqual(calls.at(-1), ["alarm", 17, 0]);
assert.match(say("set a timer for 1 hour 5 minutes"), /Timer set/); assert.deepEqual(calls.at(-1), ["timer", 3900]);
assert.match(say("turn on the flashlight"), /on/); assert.deepEqual(calls.at(-1), ["torch", true]);
assert.match(say("torch off"), /off/); assert.deepEqual(calls.at(-1), ["torch", false]);
assert.match(say("turn on wifi"), /tap the switch/); assert.deepEqual(calls.at(-1), ["panel", "wifi"]);
assert.match(say("turn off bluetooth"), /tap the switch/); assert.deepEqual(calls.at(-1), ["panel", "bluetooth"]);

// Must not catch normal chat or other features.
for (const t of ["what is the weather in Hyderabad", "open whatsapp", "send WhatsApp to 9876543210 saying hi", "tell me a joke", "what time is it", "open phonepe"]) assert.equal(say(t), null, t);

console.log("automation tests passed");
