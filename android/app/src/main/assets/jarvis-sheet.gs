/*
 * KALKI's sheet helper: lets Jarvis on your phone read and fill your Google Sheets.
 *
 * You paste this once into a new project at script.google.com and deploy it as a web app that runs as you. It works only for
 * your own phone: the first KALKI that connects leaves a long secret key here, and every later request must carry that
 * same key. Anyone else who finds the address gets "no". It uses only Google Sheets, nothing else in your account.
 *
 * New phone? Choose forgetPhone in the list at the top of the editor and press Run, then connect KALKI again.
 */

var VERSION = 1;
var LOCK_MS = 20000;        // how long a request waits for the one before it
var JOBS = 30, UNDOS = 20;  // finished jobs and undo notes kept in Script Properties (500 KB in all, 9 KB each)
var MAX_NOTE = 8500;        // bytes, a little under that 9 KB
var MAX_CHOICES = 100;      // drop-down choices sent to the phone for one column

/** Run this once in the editor if you want Google to ask for the permission before you deploy. */
function allow() {
  SpreadsheetApp.getActiveSpreadsheet();
  console.log('Done. KALKI may now work with your sheets. Next: Deploy > New deployment > Web app.');
}

/** Run this by hand for a new phone: the next KALKI that connects is the one this script obeys. */
function forgetPhone() {
  PropertiesService.getScriptProperties().deleteProperty('key');
  console.log('Forgotten. Connect KALKI on the new phone now.');
}

/** Opening the address in a browser only says that it runs. */
function doGet(e) {
  return ContentService.createTextOutput("KALKI's sheet helper is running. Copy this page's address into KALKI.")
    .setMimeType(ContentService.MimeType.TEXT);
}

/** Every request from the phone. Always answers with JSON, whatever goes wrong. */
function doPost(e) {
  var answer;
  try { answer = handle_(e && e.postData ? e.postData.contents : ''); } catch (err) { answer = failure_(err); }
  return ContentService.createTextOutput(JSON.stringify(answer)).setMimeType(ContentService.MimeType.JSON);
}

// ---------------------------------------------------------------- requests

function handle_(body) {
  var q = null;
  try { if (body && body.length < 200000) q = JSON.parse(body); } catch (err) { q = null; /* not JSON: answered below */ }
  if (!q || typeof q !== 'object' || Array.isArray(q)) fail_('request', { detail: 'not a request' });
  checkKey_(q.key);
  var run = Object.prototype.hasOwnProperty.call(COMMANDS, q.do) ? COMMANDS[q.do] : null;
  if (!run) fail_('request', { detail: 'unknown command' });
  if (q.do === 'hello') return { ok: true, v: VERSION };
  if (!run.writes) return run(q, openSheet_(q.sheet), null);

  if (typeof q.id !== 'string' || !q.id || q.id.length > 100) fail_('request', { detail: 'no id' });
  return locked_(function () {
    var notes = readNotes_(), before = notes.answer(q.id);
    if (before) { before.again = true; return before; }
    var answer = run(q, openSheet_(q.sheet), notes);
    notes.save(q.id, answer);
    return answer;
  });
}

/** One writer at a time, so two requests can't take the same empty row. */
function locked_(work) {
  var lock = LockService.getScriptLock();
  if (!lock.tryLock(LOCK_MS)) fail_('busy');
  try { return work(); } finally { lock.releaseLock(); }
}

/** The first key that comes is kept; after that only the same key is let in. The key is never logged or sent back. */
function checkKey_(key) {
  if (typeof key !== 'string' || key.length < 32 || key.length > 200) fail_('key');
  var props = PropertiesService.getScriptProperties(), kept = props.getProperty('key');
  if (!kept) kept = locked_(function () {
    var now = props.getProperty('key');
    if (!now) props.setProperty('key', now = key);
    return now;
  });
  // Compares every letter, so the time taken does not tell how much of a guess was right.
  var wrong = kept.length ^ key.length;
  for (var i = 0; i < kept.length; i++) wrong |= kept.charCodeAt(i) ^ key.charCodeAt(i % key.length);
  if (wrong) fail_('key');
}

function fail_(code, extra) {
  var answer = { ok: false, error: code };
  for (var k in extra || {}) answer[k] = extra[k];
  var err = new Error(code);
  /** @type {any} */ (err).answer = answer;
  throw err;
}

function failure_(err) {
  if (err && err.answer) return err.answer;
  return { ok: false, error: 'google', detail: String(err && err.message || err).slice(0, 200) };
}

// ---------------------------------------------------------------- what was done before (same job twice, undo)

/**
 * All notes, read in one call. Slots j0..j29 hold the answers of the last jobs, u0..u19 the undo note of the last sheets. A full
 * set takes the place of the oldest, so nothing has to be deleted and saving is one call too.
 */
function readNotes_() {
  var props = PropertiesService.getScriptProperties(), cache = CacheService.getScriptCache();
  var all = props.getProperties(), write = {};
  function slots(letter, count) {
    var list = [];
    for (var i = 0; i < count; i++) {
      var note = null;
      try { note = JSON.parse(all[letter + i] || 'null'); } catch (err) { note = null; /* a damaged note counts as none */ }
      list.push({ name: letter + i, note: note, t: note ? note.t : 0 });
    }
    return list;
  }
  function slotFor(list, same) {
    for (var i = 0; i < list.length; i++) if (list[i].note && same(list[i].note)) return list[i].name;
    return list.reduce(function (a, b) { return b.t < a.t ? b : a; }).name;
  }
  var jobs = slots('j', JOBS), undos = slots('u', UNDOS);
  return {
    answer: function (id) {
      for (var i = 0; i < jobs.length; i++) if (jobs[i].note && jobs[i].note.i === id) return jobs[i].note.a;
      var kept = cache.get('job:' + id);
      return kept ? JSON.parse(kept) : null;
    },
    undo: function (sheetId) {
      for (var i = 0; i < undos.length; i++) if (undos[i].note && undos[i].note.s === sheetId) return undos[i].note;
      return null;
    },
    setUndo: function (sheetId, note) {
      note.s = sheetId; note.t = Date.now();
      var text = JSON.stringify(note);
      // Too long to keep (very long texts): then there is nothing to undo, rather than half of it.
      if (bytes_(text) > MAX_NOTE) text = JSON.stringify({ s: sheetId, t: note.t, cells: [] });
      write[slotFor(undos, function (n) { return n.s === sheetId; })] = text;
    },
    save: function (id, answer) {
      var text = JSON.stringify({ i: id, t: Date.now(), a: answer });
      if (bytes_(text) > MAX_NOTE) text = JSON.stringify({ i: id, t: Date.now(), a: { ok: true, row: answer.row, added: answer.added, wrote: {}, left: [] } });
      write[slotFor(jobs, function (n) { return n.i === id; })] = text;
      // The sheet is already written, so a full store must not turn a finished job into an error.
      try { props.setProperties(write); } catch (err) { console.warn('Could not keep the note of this job: ' + err.message); }
      try { cache.put('job:' + id, JSON.stringify(answer), 21600); } catch (err) { console.warn('Could not cache this job: ' + err.message); }
    }
  };
}

function bytes_(text) { return encodeURIComponent(text.replace(/[\ud800-\udfff]/g, 'xx')).replace(/%../g, 'x').length; }

// ---------------------------------------------------------------- opening

function openSheet_(id) {
  if (typeof id !== 'string' || !/^[\w-]{15,120}$/.test(id)) fail_('request', { detail: 'no sheet id' });
  for (var attempt = 1; ; attempt++) {
    try { return SpreadsheetApp.openById(id); } catch (err) {
      // An Excel file in Drive fails with "Service Spreadsheets failed while accessing document"; so does a short hiccup at Google.
      // They differ in the id: uploaded files have 33 letters, real Google Sheets 44.
      if (!/Service\s+Spreadsheets|timed out/i.test(err.message)) fail_('no_access');
      if (id.length < 40) fail_('not_sheet');
      if (attempt === 2) throw err;
    }
  }
}

function pickTab_(ss, wanted) {
  var tabs = visibleTabs_(ss), name = clean_(wanted);
  if (!name) return tabs[0] || fail_('no_tab', { tabs: [] });
  for (var i = 0; i < tabs.length; i++) if (same_(tabs[i].getName(), name)) return tabs[i];
  return fail_('no_tab', { tabs: tabs.map(function (t) { return t.getName(); }) });
}

/** Chart-only tabs have no cells, so they are left out as well. */
function visibleTabs_(ss) {
  return ss.getSheets().filter(function (t) { return !t.isSheetHidden() && t.getType() === SpreadsheetApp.SheetType.GRID; });
}

// ---------------------------------------------------------------- reading the tab

/**
 * The whole tab, read once. Rows and columns are counted from 1, as in the sheet: t.v[row][col]. Formulas are read only where they
 * matter (all of them in a small tab; the top, the end and the wanted row in a long one), because that call is slow.
 */
function readTab_(ss, tab) {
  var rows = tab.getLastRow(), width = tab.getLastColumn();
  if (!rows || !width) fail_('empty');
  var t = {
    ss: ss, tab: tab, rows: rows, width: width, year: 0, serial: 0, ownRules: false, v: shift_(tab.getRange(1, 1, rows, width).getValues()), f: [], chunk: 250,
    us: /^en_US/i.test(ss.getSpreadsheetLocale() || 'en_US'), zone: ss.getSpreadsheetTimeZone(), head: 0, array: [], cols: [], byCol: [], date: 0, last: 0, total: 0
  };
  t.head = headingRow_(t);
  if (!t.head) fail_('empty');
  nameColumns_(t);
  if (!t.cols.length) fail_('empty');
  if (rows <= 1000) loadFormulas_(t, 1, rows); else loadFormulas_(t, t.head, Math.min(rows, t.head + 20));
  for (var r = t.head; r <= Math.min(rows, t.head + 3); r++) for (var c = 1; c <= width; c++) {
    if (/ARRAYFORMULA|BYROW\(|MAP\(|^=\s*\{/i.test(formula_(t, r, c))) t.array[c] = true; // one formula fills the whole column
  }
  // Last row with something a person wrote, and a "Total" row under the data, which stays the last one.
  t.last = lastUsed_(t, rows);
  if (isTotal_(t, t.last)) { t.total = t.last; t.last = lastUsed_(t, t.total - 1); }
  // A running number (S.No) is filled by this script. Numbers written in advance do not make a row used.
  var serial = t.cols.filter(function (col) { return /^(s|sr|sl)[.\s]*no\.?$|^serial( no| number)?\.?$|^#$/i.test(col.name); })[0];
  if (serial && t.cols.length > 1) {
    t.serial = serial.c;
    var used = lastUsed_(t, t.last), n = used > t.head ? t.v[used][serial.c] : 0;
    if (typeof n === 'number' && n % 1 === 0 && !isFormula_(formula_(t, used > t.head ? used : t.head + 1, serial.c))) t.last = used; else t.serial = 0;
  }
  t.date = dateColumn_(t);
  return t;
}

function shift_(grid) { return [[]].concat(grid.map(function (row) { return [''].concat(row); })); }

function loadFormulas_(t, from, to) {
  t.tab.getRange(from, 1, to - from + 1, t.width).getFormulasR1C1().forEach(function (row, i) { t.f[from + i] = [''].concat(row); });
}

/** The formula in a cell, '' when none. Going up a long tab reads bigger and bigger pieces, so it takes few calls. */
function formula_(t, r, c) {
  if (r < 1 || r > t.rows) return '';
  if (!t.f[r]) { loadFormulas_(t, Math.max(1, r - t.chunk + 1), r); t.chunk *= 2; }
  return t.f[r][c] || '';
}

/** "=200+300" is only a typed sum, so it counts as a value; a formula looks at other cells or calls a function. */
function isFormula_(f) { return !!f && !/^=[\d\s+\-*\/().,%]+$/.test(f); }

/** Blank, spaces, or a box that is not ticked. */
function empty_(v) { return v === '' || v === null || v === undefined || v === false || (typeof v === 'string' && !v.trim()); }

function isDate_(v) { return Object.prototype.toString.call(v) === '[object Date]'; }
function clean_(s) { return String(s === null || s === undefined ? '' : s).replace(/\s+/g, ' ').trim(); }
function same_(a, b) { return clean_(a).toLowerCase() === clean_(b).toLowerCase(); }

/** The first of the top 10 rows with two or more cells, all text; else the first row with anything in it. */
function headingRow_(t) {
  var first = 0;
  for (var r = 1; r <= t.rows && (r <= 10 || !first); r++) {
    var full = t.v[r].filter(function (v) { return !empty_(v); });
    if (full.length && !first) first = r;
    if (r <= 10 && full.length > 1 && full.every(function (v) { return typeof v === 'string'; })) return r;
  }
  return first;
}

function nameColumns_(t) {
  var shown = null, taken = {};
  for (var c = 1; c <= t.width; c++) {
    var v = t.v[t.head][c];
    if (empty_(v)) continue;
    if (typeof v !== 'string') { // a number or a date as heading: use it as it is shown
      if (!shown) shown = [''].concat(t.tab.getRange(t.head, 1, 1, t.width).getDisplayValues()[0]);
      v = shown[c];
    }
    var base = clean_(v), name = base;
    for (var n = 2; taken[name.toLowerCase()]; n++) name = base + ' ' + n;
    taken[name.toLowerCase()] = true;
    t.cols.push(t.byCol[c] = { name: name, c: c });
  }
}

/** The last row up to "from" with a real value. Formulas, unticked boxes and blanks don't count; the heading row is the least. */
function lastUsed_(t, from) {
  for (var r = from; r > t.head; r--) for (var c = 1; c <= t.width; c++) {
    if (c !== t.serial && !t.array[c] && !empty_(t.v[r][c]) && !isFormula_(formula_(t, r, c))) return r;
  }
  return t.head;
}

/** A row that starts with "Total" and adds up the rows above it. */
function isTotal_(t, r) {
  if (r <= t.head) return false;
  var first = t.v[r].filter(function (v) { return !empty_(v); })[0];
  if (typeof first !== 'string' || !/^\W*((grand|sub|net)[\s-]*)?totals?\b|^\W*sum\b/i.test(first)) return false;
  for (var c = 1; c <= t.width; c++) if (/R\[-\d+\]|SUM\(|SUBTOTAL\(/i.test(formula_(t, r, c))) return true;
  return false;
}

// ---------------------------------------------------------------- dates

var DATE_WORDS = ['date', 'dt', 'day', 'din', 'tareekh', 'tarikh', 'tareeq', 'tedi', 'tedhi', 'thedi', '\u0924\u093e\u0930\u0940\u0916', '\u0926\u093f\u0928\u093e\u0902\u0915', '\u0c24\u0c47\u0c26\u0c40'];
var OTHER_DATES = /\b(due|birth|expiry|expires?|expiration|exp|delivery|return|next|end|last|renewal|join|joining|deadline|follow|dob|until|valid)\b/i;
var MONTHS = ['january', 'february', 'march', 'april', 'may', 'june', 'july', 'august', 'september', 'october', 'november', 'december'];
var DAYS = ['sunday', 'monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday'];

/** The column that says which day a row is for; 0 when there is none. */
function dateColumn_(t) {
  var best = 0, rank = 9;
  t.cols.forEach(function (col) {
    var words = col.name.toLowerCase().split(/[\s.,:;\/()\[\]_&*-]+/).filter(String), r = 9;
    if (words.length === 1 && DATE_WORDS.indexOf(words[0]) >= 0) r = words[0] === 'date' ? 0 : 2;
    else if (words.indexOf('date') >= 0 && !OTHER_DATES.test(col.name)) r = 1;
    // "Day" may hold Monday or 1, 2, 3: only a column with dates in it (or nothing yet) is the one.
    if (r < rank && dateShare_(t, col.c, true) >= 0.5) { best = col.c; rank = r; }
  });
  for (var c = 1; !best && c <= t.width; c++) {
    if (!(t.byCol[c] && OTHER_DATES.test(t.byCol[c].name)) && dateShare_(t, c, false) > 0.5) best = c;
  }
  return best;
}

/** How much of a column is dates, 0 to 1. With text=true dates written as text count and an empty column is a yes. */
function dateShare_(t, c, text) {
  var full = 0, dates = 0;
  for (var r = t.head + 1; r <= t.rows; r++) {
    var v = t.v[r][c];
    if (empty_(v) || r === t.total) continue;
    full++;
    if (isDate_(v) ? v.getFullYear() > 1950 : text && typeof v === 'string' && readDay_(v, t.us)) dates++; // a time alone is a date in 1899
  }
  return full ? dates / full : text ? 1 : 0;
}

/** The day asked for: its number parts and where it starts and ends in the sheet's own time zone. */
function day_(t, text) {
  var iso = text || Utilities.formatDate(new Date(), t.zone, 'yyyy-MM-dd');
  var m = /^(\d{4})-(\d\d)-(\d\d)$/.exec(String(iso));
  var next = m ? new Date(Date.UTC(+m[1], +m[2] - 1, +m[3] + 1)) : null;
  if (!next || new Date(next.getTime() - 86400000).toISOString().slice(0, 10) !== iso) fail_('request', { detail: 'bad date' });
  t.year = +m[1];
  var start = Utilities.parseDate(iso, t.zone, 'yyyy-MM-dd');
  return { y: +m[1], m: +m[2], d: +m[3], start: start, from: start.getTime(), to: Utilities.parseDate(next.toISOString().slice(0, 10), t.zone, 'yyyy-MM-dd').getTime() };
}

/** The row for a day, 0 when none. The last one wins. */
function dayRow_(t, day) {
  if (t.date) for (var r = t.rows; r > t.head; r--) if (isDay_(t, t.v[r][t.date], day)) return r;
  return 0;
}

function isDay_(t, v, day) {
  if (isDate_(v)) { var ms = v.getTime(); return ms >= day.from && ms < day.to; }
  if (typeof v !== 'string' || !v) return false;
  var got = readDay_(v, t.us);
  return !!got && got.m === day.m && got.d === day.d && (!got.y || got.y === day.y);
}

/**
 * Reads a date written as text: 2027-01-01, 01/01/2027, 1-1-27, 1 Jan, 1st January 2027, Jan 1, Fri 1 Jan 2027. Day first, or month
 * first in an American sheet. Gives the numbers (y = 0 when no year is written) and what each part was; null when it is no date.
 */
function readDay_(text, us) {
  var s = text.trim().replace(/[\sT,]+\d{1,2}:\d{2}.*$/, '');
  if (!s || s.length > 40) return null;
  var parts = s.split(/(\d+|[A-Za-z]+)/), nums = [], month = 0, roles = [], between = '';
  for (var i = 1; i < parts.length; i += 2) {
    var p = parts[i], w = p.toLowerCase();
    if (!/^[\s\/.,-]*$/.test(parts[i + 1])) return null;
    if (/^\d/.test(p)) { nums.push(i); if (nums.length > 1) between += parts[i - 1].trim(); }
    else if (/^(st|nd|rd|th)$/.test(w) && !parts[i - 1]) roles[i] = 'th';
    else if (w.length > 2 && name_(MONTHS, w) >= 0 && !month) { month = name_(MONTHS, w) + 1; roles[i] = 'mon'; }
    else if (w.length > 2 && name_(DAYS, w) >= 0) roles[i] = 'day';
    else if (w !== 'of') return null;
  }
  if (parts[0]) return null;
  var size = nums.map(function (n) { return parts[n].length; }), order;
  if (month) order = nums.length === 1 ? ['d'] : nums.length === 2 ? (size[0] === 4 ? ['y', 'd'] : ['d', 'y']) : null;
  else if (!/^[\/.-]{1,2}$/.test(between) || (nums.length === 2 && between === '.')) return null; // 1.5 is a number, not 1 May
  else order = nums.length === 3 ? (size[0] === 4 ? ['y', 'm', 'd'] : us ? ['m', 'd', 'y'] : ['d', 'm', 'y']) : us ? ['m', 'd'] : ['d', 'm'];
  if (!order || order.length !== nums.length) return null;
  var got = { y: 0, m: month, d: 0, parts: parts, roles: roles };
  order.forEach(function (role, k) { got[role] = +parts[nums[k]]; roles[nums[k]] = role; });
  if (!month && got.m > 12 && got.d <= 12 && size[0] !== 4) { // 1/25/2027 can only be one way round
    var m = got.m; got.m = got.d; got.d = m;
    roles.forEach(function (role, k) { if (role === 'm') roles[k] = 'd'; else if (role === 'd') roles[k] = 'm'; });
  }
  var year = order.indexOf('y') < 0 ? 0 : size[order.indexOf('y')];
  if (year && year !== 2 && year !== 4) return null;
  if (year === 2) got.y += 2000;
  return got.m >= 1 && got.m <= 12 && got.d >= 1 && got.d <= 31 ? got : null;
}

function name_(list, w) { for (var i = 0; i < list.length; i++) if (list[i].indexOf(w) === 0 || (w === 'sept' && i === 8 && list === MONTHS)) return i; return -1; }

/** Writes a day the way the texts above it are written: same order, same signs, zeros, long or short names. */
function writeDay_(samples, day, us) {
  var got = readDay_(samples[0], us), all = samples.join(' ');
  var zero = /(^|\D)0\d(\D|$)/.test(all) || (got.roles.indexOf('mon') < 0 && !/(^|\D)\d(\D|$)/.test(all));
  var weekday = new Date(Date.UTC(day.y, day.m - 1, day.d)).getUTCDay();
  function two(n) { return zero && n < 10 ? '0' + n : String(n); }
  function word(list, i, like) {
    var w = like.length > 3 && like.toLowerCase() !== 'sept' ? list[i] : list[i].slice(0, 3);
    return like === like.toUpperCase() ? w.toUpperCase() : like === like.toLowerCase() ? w : w.charAt(0).toUpperCase() + w.slice(1);
  }
  return got.parts.map(function (p, i) {
    switch (got.roles[i]) {
      case 'y': return p.length === 2 ? String(day.y).slice(2) : String(day.y);
      case 'm': return two(day.m);
      case 'd': return two(day.d);
      case 'mon': return word(MONTHS, day.m - 1, p);
      case 'day': return word(DAYS, weekday, p);
      case 'th': return day.d % 10 === 1 && day.d !== 11 ? 'st' : day.d % 10 === 2 && day.d !== 12 ? 'nd' : day.d % 10 === 3 && day.d !== 13 ? 'rd' : 'th';
      default: return p;
    }
  }).join('');
}

// ---------------------------------------------------------------- columns: what each one takes

/**
 * Sets kind and choices of every column, as they are for the given row (or the row under the last one). A new row takes the rules of
 * the row above it, as it will get a copy of them.
 */
function describe_(t, row) {
  var ref = row && row <= t.last ? row : Math.max(t.last, t.head + 1), rules = [];
  if (ref <= t.tab.getMaxRows()) rules = [t.tab.getRange(ref, 1, 1, t.width).getDataValidations()[0]];
  if (row > ref && row !== t.total && row <= t.tab.getMaxRows()) {
    rules.unshift(t.tab.getRange(row, 1, 1, t.width).getDataValidations()[0]);
    t.ownRules = rules[0].some(Boolean);
  }
  t.cols.forEach(function (col) {
    var rule = null, kind = '';
    for (var i = 0; i < rules.length && !rule; i++) rule = rules[i][col.c - 1];
    if (rule) {
      var type = rule.getCriteriaType(), args = rule.getCriteriaValues(), is = SpreadsheetApp.DataValidationCriteria;
      if (type === is.CHECKBOX) { kind = 'check'; if (args && args.length) col.boxes = args; }
      if (type === is.VALUE_IN_LIST) col.list = args[0];
      if (type === is.VALUE_IN_RANGE) col.list = flat_(args[0].getValues());
    }
    if (col.list) col.choices = col.list.map(function (v) { return clean_(isDate_(v) ? Utilities.formatDate(v, t.zone, 'd/M/yyyy') : v); });
    var above = lastValue_(t, col.c);
    if (col.c === t.date) kind = 'date';
    else if (t.array[col.c] || col.c === t.serial || copyFrom_(t, col.c, row) || (row && row !== t.total && isFormula_(formula_(t, row, col.c)))) kind = 'formula';
    else if (!kind) kind = above === true ? 'check' : dateShare_(t, col.c, false) > 0.5 ? 'date' : 'text';
    col.kind = kind;
  });
}

function flat_(grid) {
  var seen = {}, out = [];
  grid.forEach(function (row) { row.forEach(function (v) { var k = clean_(v).toLowerCase(); if (!empty_(v) && !seen[k]) { seen[k] = true; out.push(v); } }); });
  return out;
}

/** The nearest row with a formula in this column, out of the three rows at the end of the data (or the first, filled in advance). */
function copyFrom_(t, c, row) {
  var end = row && row <= t.last ? row : t.last;
  for (var r = end; r > Math.max(t.head, end - 3); r--) if (isFormula_(formula_(t, r, c))) return r;
  return t.last === t.head && isFormula_(formula_(t, t.head + 1, c)) && t.head + 1 !== t.total ? t.head + 1 : 0;
}

/** The value nearest to the end of a column, '' when it is empty. */
function lastValue_(t, c) {
  for (var r = t.last; r > t.head; r--) if (!empty_(t.v[r][c])) return t.v[r][c];
  return '';
}

/**
 * How a given value goes into a cell: { how, v }.
 *  number, bool, date: written as they are.   clear: empties the cell.
 *  raw: a text that Sheets may read as if typed (a drop-down choice, 9:30, 50%).
 *  text: stays exactly this text.
 */
function plan_(t, col, v) {
  if (v === null || v === undefined || (typeof v === 'string' && !v.trim())) return { how: 'clear', v: '' };
  if (typeof v === 'object') fail_('request', { detail: 'bad value', column: col.name });
  var s = clean_(v);
  if (col.list) {
    for (var i = 0; i < col.list.length; i++) if (same_(col.choices[i], s)) {
      var pick = col.list[i];
      return typeof pick !== 'string' ? { how: isDate_(pick) ? 'date' : typeof pick === 'boolean' ? 'bool' : 'number', v: pick }
        : { how: /^-?(0|[1-9]\d*)(\.\d+)?%?$|^(true|false)$/i.test(pick) ? 'raw' : 'text', v: pick }; // "10-12" is a class, not a date
    }
    fail_('choice', { column: col.name, choices: col.choices.slice(0, MAX_CHOICES) });
  }
  if (col.kind === 'check') {
    var on = v === true || /^(true|yes|y|done|tick|ticked|check|checked|on|1|haan|ha|avunu)$/i.test(s);
    if (!on && v !== false && !/^(false|no|n|not done|untick|unticked|uncheck|unchecked|off|0|nahi|nahin|ledu)$/i.test(s)) fail_('choice', { column: col.name, choices: ['yes', 'no'] });
    return !col.boxes ? { how: 'bool', v: on } : on ? { how: 'raw', v: col.boxes[0] } : col.boxes.length > 1 ? { how: 'raw', v: col.boxes[1] } : { how: 'clear', v: '' };
  }
  if (typeof v === 'number') return isFinite(v) ? { how: 'number', v: v } : { how: 'text', v: s };
  if (typeof v === 'boolean') return { how: 'bool', v: v };
  var above = lastValue_(t, col.c);
  if (col.kind === 'date' && typeof above !== 'string' || (col.kind === 'date' && !above)) {
    var got = readDay_(s, t.us);
    if (got) return { how: 'date', v: Utilities.parseDate((got.y || t.year) + '-' + got.m + '-' + got.d, t.zone, 'yyyy-M-d') };
  }
  if (/^[=+\-@']|^0\d/.test(s) || (typeof above === 'string' && above)) return { how: 'text', v: v };
  // 5,000 is written as the number, so the cell keeps its own format. Over 15 digits a number would lose its last ones.
  if (/^(\d+|\d{1,3}(,\d{2,3})+)(\.\d+)?$/.test(s) && s.replace(/\D/g, '').length < 16) return { how: 'number', v: Number(s.replace(/,/g, '')) };
  return { how: /^([\u20b9$\u20ac\u00a3]\s?)?\d[\d,]{0,14}(\.\d+)?\s?%?$/.test(s) || /^\d{1,2}:\d\d(:\d\d)?(\s?[ap]m)?$/i.test(s) ? 'raw' : 'text', v: v };
}

/**
 * Puts one planned value in a cell. setValue() reads a text the way Sheets reads typing: "=1+1" and "+5" become formulas or sums, 0987 loses
 * its zero, 5/6 turns into a date. An apostrophe in front stops that and is not part of the text afterwards. It is used instead of
 * the plain text format "@", because that format would stay behind in the cell and be copied to all later rows. Only a cell
 * that already has the format "@" gets the text bare: there nothing is read, and an apostrophe might be shown.
 */
function put_(cell, plan, format) {
  if (plan.how === 'clear') cell.clearContent();
  else if (plan.how === 'text') cell.setValue(format !== '@' && quote_(plan.v) ? "'" + plan.v : plan.v);
  else cell.setValue(plan.v);
}

/** True when Sheets could take this text for something else: a formula, or digits with only date, time and money words. */
function quote_(s) {
  if (/^[=+\-@']/.test(s.trim()) || /^\s*(true|false)\s*$/i.test(s)) return true;
  if (!/\d/.test(s)) return false;
  return (s.toLowerCase().match(/[a-z]+|[^\x00-\x7f]{2,}/g) || []).every(function (w) {
    return w.length < 3 || name_(MONTHS, w) >= 0 || name_(DAYS, w) >= 0 || /^(inr|usd|eur|gbp|aed)$/.test(w);
  });
}

// ---------------------------------------------------------------- the commands

var COMMANDS = { hello: hello_, info: info_, read: read_, fill: fill_, set: set_, new: new_, undo: undo_, columns: columns_ };
[fill_, set_, new_, undo_, columns_].forEach(function (f) { /** @type {any} */ (f).writes = true; });

function hello_() { return { ok: true, v: VERSION }; }

function info_(q, ss) {
  var tab = pickTab_(ss, q.tab), t = readTab_(ss, tab), row = dayRow_(t, day_(t, q.date));
  describe_(t, row);
  var today = null;
  if (row) { today = shown_(t, row); if (t.byCol[t.date]) delete today[t.byCol[t.date].name]; }
  return {
    ok: true, title: ss.getName(), url: ss.getUrl(), tab: tab.getName(), tabs: visibleTabs_(ss).map(function (s) { return s.getName(); }),
    columns: t.cols.map(function (col) {
      var out = { name: col.name, kind: col.kind };
      if (col.choices) /** @type {any} */ (out).choices = col.choices.slice(0, MAX_CHOICES);
      return out;
    }),
    today: today, rows: t.last - t.head
  };
}

function read_(q, ss) {
  var tab = pickTab_(ss, q.tab), t = readTab_(ss, tab);
  var row = q.which === 'last' ? (t.last > t.head ? t.last : 0) : dayRow_(t, day_(t, q.date));
  if (!row) fail_('no_row');
  return { ok: true, row: row, values: shown_(t, row), title: ss.getName(), tab: tab.getName() };
}

/** The filled cells of a row, as the sheet shows them. */
function shown_(t, row) {
  var show = t.tab.getRange(row, 1, 1, t.width).getDisplayValues()[0], out = {};
  t.cols.forEach(function (col) { if (!empty_(t.v[row][col.c]) && show[col.c - 1].trim()) out[col.name] = show[col.c - 1]; });
  return out;
}

function fill_(q, ss, notes) { return write_(q, ss, notes, 'fill'); }
function set_(q, ss, notes) { return write_(q, ss, notes, 'set'); }
function new_(q, ss, notes) { return write_(q, ss, notes, 'new'); }

function write_(q, ss, notes, how) {
  var given = q.values;
  if (!given || typeof given !== 'object' || Array.isArray(given) || !Object.keys(given).length) fail_('request', { detail: 'no values' });
  var tab = pickTab_(ss, q.tab), t = readTab_(ss, tab), day = day_(t, q.date), replace = how === 'set' || q.replace === true, names = t.cols.map(function (col) { return col.name; });
  var wanted = Object.keys(given).map(function (name) {
    var col = t.cols.filter(function (one) { return same_(one.name, name); })[0];
    return { col: col || fail_('no_column', { column: clean_(name), columns: names }), value: given[name] };
  }).filter(function (w) {
    if (w.col.c !== t.date) return true;
    var got = readDay_(String(w.value), t.us); // a date given by hand is the day the row is for
    if (!got) fail_('request', { detail: 'bad date', column: w.col.name });
    day = day_(t, (got.y || day.y) + '-' + two_(got.m) + '-' + two_(got.d));
    return false;
  });

  var row = how === 'new' ? 0 : t.date ? dayRow_(t, day) : how === 'set' && t.last > t.head ? t.last : 0;
  var added = !row, insert = false;
  if (added) {
    row = t.last + 1;
    insert = row === t.total; // no free row between the data and "Total"
  }
  describe_(t, row);

  // Everything is checked before the first cell is touched.
  var cells = [], old = {}, clash = {}, now = added ? [] : null;
  wanted.forEach(function (w) { if (w.col.kind === 'formula') fail_('protected', { column: w.col.name }); });
  wanted.forEach(function (w) {
    if (!replace && clean_(w.value) === '') return; // an empty answer fills nothing
    var c = w.col.c, plan = plan_(t, w.col, w.value), had = insert || row > t.rows ? '' : t.v[row][c], off = w.col.boxes && w.col.boxes[1];
    if (!empty_(had) && !(off && same_(had, off)) && !equal_(had, plan)) {
      if (!now) now = tab.getRange(row, 1, 1, t.width).getDisplayValues()[0];
      (replace ? old : clash)[w.col.name] = now[c - 1];
    }
    cells.push({ c: c, name: w.col.name, plan: plan, had: had, f: added ? '' : formula_(t, row, c), skip: equal_(had, plan) });
  });
  if (Object.keys(clash).length) fail_('conflict', { old: clash, row: row });
  if (!cells.length) fail_('request', { detail: 'no values' });

  // Cells this script adds by itself in a new row: the day, the running number, the formulas of the row above.
  var copies = [];
  if (added) {
    var ready = insert || row > t.rows ? [] : t.f[row] || (formula_(t, row, 1), t.f[row]);
    if (t.date) cells.push({ c: t.date, name: '', plan: null, had: '', f: ready[t.date] || '', skip: isFormula_(ready[t.date]), day: true });
    if (t.serial && (insert || row > t.rows || empty_(t.v[row][t.serial]))) {
      cells.push({ c: t.serial, name: '', plan: { how: 'number', v: (t.last > t.head ? t.v[t.last][t.serial] : 0) + 1 }, had: '', f: '', skip: false });
    }
    for (var c = 1; c <= t.width; c++) {
      var from = c === t.date || t.array[c] ? 0 : copyFrom_(t, c, row);
      if (from && !isFormula_(ready[c]) && !cells.some(function (x) { return x.c === c; })) copies.push({ c: c, f: formula_(t, from, c) });
    }
  }
  var some = allowed_(t, added ? Math.min(row, tab.getMaxRows()) : row, cells);
  if (some) copies = copies.filter(function (x) { return some.indexOf(x.c) >= 0; });

  var note = { g: tab.getSheetId(), row: row, added: added, cells: [], copies: [] };
  try {
    if (added) makeRow_(t, row, insert, some);
    var line = tab.getRange(row, 1, 1, t.width), formats = line.getNumberFormats()[0];
    cells.forEach(function (x) {
      var format = formats[x.c - 1];
      if (x.day && !x.skip) { x.plan = dayPlan_(t, day); format = dayFormat_(t, row, x.plan, format); }
      if (x.skip) return;
      note.cells.push({ c: x.c, n: x.name, o: pack_(x.had), f: x.f, m: format });
      put_(tab.getRange(row, x.c), x.plan, format);
    });
    copies.forEach(function (x) { note.copies.push(x.c); tab.getRange(row, x.c).setFormulaR1C1(x.f); });
    SpreadsheetApp.flush();
    var after = checkRow_(t, line, row, cells, formats, day, note);
  } catch (err) {
    takeBack_(tab, note); // half a row is worse than none
    if (!err.answer && /protected/i.test(err.message)) fail_('protected', { column: cells[0].name });
    throw err;
  }

  var answer = { ok: true, row: row, added: added, wrote: {}, left: [], title: ss.getName(), tab: tab.getName() };
  if (Object.keys(old).length || how === 'set') /** @type {any} */ (answer).old = old;
  cells.forEach(function (x) { if (x.name) answer.wrote[x.name] = after.shown[x.c - 1]; });
  t.cols.forEach(function (col) { if (col.kind !== 'formula' && col.c !== t.date && empty_(after.values[col.c - 1])) answer.left.push(col.name); });
  note.cells.forEach(function (x) { x.w = pack_(after.values[x.c - 1]); x.s = after.shown[x.c - 1]; });
  notes.setUndo(q.sheet, note);
  return answer;
}

function two_(n) { return n < 10 ? '0' + n : String(n); }

/** True when the cell already holds what should be written. */
function equal_(had, plan) {
  if (plan.how === 'clear') return empty_(had);
  if (isDate_(had) || isDate_(plan.v)) return isDate_(had) && isDate_(plan.v) && had.getTime() === plan.v.getTime();
  if (typeof had === 'number' && plan.how === 'raw') return had === Number(String(plan.v).replace(/[^\d.\-%]/g, '') || NaN);
  return String(had).trim() === String(plan.v).trim();
}

/**
 * Says "protected" before anything is written. One question for the whole row; cell by cell only when the answer is no. Gives null when
 * the whole row may be changed, else the columns that may be.
 */
function allowed_(t, row, cells) {
  if (t.tab.getRange(row, 1, 1, t.width).canEdit()) return null;
  var free = [];
  for (var c = 1; c <= t.width; c++) if (t.tab.getRange(row, c).canEdit()) free.push(c);
  cells.forEach(function (x) { if (!x.skip && free.indexOf(x.c) < 0) fail_('protected', { column: x.name || (t.byCol[x.c] || {}).name || '' }); });
  return free;
}

/** Makes the new row ready: a real row in the grid, with the looks, drop-downs and boxes of the row above. */
function makeRow_(t, row, insert, some) {
  var tab = t.tab, paste = SpreadsheetApp.CopyPasteType;
  if (insert) {
    tab.insertRowBefore(row);
    for (var c = 1; c <= t.width; c++) {
      var longer = longerSum_(formula_(t, t.total, c), row);
      if (longer) tab.getRange(row + 1, c).setFormulaR1C1(longer);
    }
  } else if (row > tab.getMaxRows()) tab.insertRowAfter(row - 1);
  if (t.last === t.head) return;
  (some || [0]).forEach(function (c) {
    var above = tab.getRange(t.last, c || 1, 1, c ? 1 : t.width), line = tab.getRange(row, c || 1, 1, c ? 1 : t.width);
    above.copyTo(line, paste.PASTE_FORMAT, false);
    if (!t.ownRules) above.copyTo(line, paste.PASTE_DATA_VALIDATION, false);
  });
}

/** =SUM(B2:B30) in the total row 31 leaves out a row put in between, so the sum is made one row longer. '' when there is no such sum. */
function longerSum_(f, row) {
  var fixed = ':R' + (row - 1) + 'C';
  if (f.indexOf(':R[-1]C') < 0 && f.indexOf(fixed) < 0) return '';
  return f.replace(/(:?)R\[-(\d+)\]C/g, function (all, colon, n) { return colon && +n === 1 ? all : colon + 'R[-' + (+n + 1) + ']C'; })
    .split(fixed).join(':R' + row + 'C');
}

/** A real date, or a text in the same style when the dates above are texts. */
function dayPlan_(t, day) {
  var texts = [];
  for (var r = t.last; r > t.head && r > t.last - 15; r--) {
    var v = t.v[r][t.date];
    if (isDate_(v) && !texts.length) break;
    if (typeof v === 'string' && readDay_(v, t.us)) texts.push(v.trim());
  }
  return texts.length ? { how: 'text', v: writeDay_(texts, day, t.us) } : { how: 'date', v: day.start };
}

/** Gives a real date a date format when the cell has none that came with the row above. Returns the format in use. */
function dayFormat_(t, row, plan, format) {
  if (plan.how !== 'date' || (t.last > t.head && isDate_(t.v[t.last][t.date]))) return format;
  for (var r = t.last; r > t.head && !isDate_(t.v[r][t.date]); r--);
  var use = r > t.head ? t.tab.getRange(r, t.date).getNumberFormat() : format === '@' ? (t.us ? 'm/d/yyyy' : 'dd/mm/yyyy') : '';
  if (!use) return format; // Sheets picks the usual date format of the sheet's country itself
  t.tab.getRange(row, t.date).setNumberFormat(use);
  return use;
}

/** Reads the row back after writing and puts right what Sheets understood differently. */
function checkRow_(t, line, row, cells, formats, day, note) {
  for (var round = 1; ; round++) {
    var values = line.getValues()[0], formulas = line.getFormulas()[0], again = false;
    for (var i = 0; round === 1 && i < cells.length; i++) {
      var x = cells[i], cell = t.tab.getRange(row, x.c), got = values[x.c - 1];
      if (x.day && x.skip && !isDay_(t, got, day)) { // the sheet's own date formula gave another day, or nothing
        note.cells.push({ c: x.c, n: '', o: '', f: x.f, m: formats[x.c - 1] });
        cell.setValue(day.start);
        again = true;
      } else if (!x.skip && x.plan.how === 'text' && (got !== x.plan.v || formulas[x.c - 1])) {
        if (formats[x.c - 1] === '@') cell.setValue("'" + x.plan.v); else cell.setNumberFormat('@').setValue(x.plan.v);
        again = true;
      }
    }
    if (!again) return { values: values, shown: line.getDisplayValues()[0] };
    SpreadsheetApp.flush();
  }
}

// ---------------------------------------------------------------- undo

function pack_(v) { return isDate_(v) ? { d: v.getTime() } : v === undefined ? '' : v; }
function unpack_(v) { return v && typeof v === 'object' ? new Date(v.d) : v; }

function undo_(q, ss, notes) {
  var note = notes.undo(q.sheet);
  if (!note || !note.cells.length) fail_('nothing');
  var tab = ss.getSheets().filter(function (s) { return s.getSheetId() === note.g; })[0];
  if (!tab || note.row > tab.getMaxRows()) fail_('changed');
  var wide = Math.max.apply(null, note.cells.concat([{ c: tab.getLastColumn() }]).map(function (x) { return x.c; }));
  var line = tab.getRange(note.row, 1, 1, wide), values = line.getValues()[0], formulas = line.getFormulas()[0], undone = {};
  note.cells.forEach(function (x) {
    if (isFormula_(formulas[x.c - 1]) || JSON.stringify(pack_(values[x.c - 1])) !== JSON.stringify(x.w)) fail_('changed');
    if (x.n) undone[x.n] = x.s;
  });
  // Something else was written in this new row since: then the row stays, with its day, and only the values go.
  var own = note.cells.map(function (x) { return x.c; });
  if (note.added && values.some(function (v, i) { return own.indexOf(i + 1) < 0 && !empty_(v) && !isFormula_(formulas[i]); })) {
    note.cells = note.cells.filter(function (x) { return x.n; });
    note.copies = [];
  }
  takeBack_(tab, note, true);
  notes.setUndo(q.sheet, { cells: [] });
  return { ok: true, undone: undone, added: note.added, row: note.row, tab: tab.getName() };
}

/** Puts back what was in the cells before. strict=false is the clean-up after a failed write, which must not hide that error. */
function takeBack_(tab, note, strict) {
  try {
    note.cells.forEach(function (x) {
      var cell = tab.getRange(note.row, x.c), old = unpack_(x.o);
      if (!note.added && x.m && cell.getNumberFormat() !== x.m) cell.setNumberFormat(x.m);
      if (x.f) cell.setFormulaR1C1(x.f);
      else if (old === '') cell.clearContent();
      else put_(cell, { how: typeof old === 'string' ? 'text' : 'raw', v: old }, x.m);
    });
    note.copies.forEach(function (c) { tab.getRange(note.row, c).clearContent(); });
    SpreadsheetApp.flush();
  } catch (err) {
    if (strict) throw err;
    console.warn('Could not take back a half-written row: ' + err.message);
  }
}

// ---------------------------------------------------------------- headings for an empty tab

function columns_(q, ss, notes) {
  var names = Array.isArray(q.columns) ? q.columns.map(clean_).filter(String) : [], tab = pickTab_(ss, q.tab);
  if (!names.length || names.length > 50) fail_('request', { detail: 'no columns' });
  if (tab.getLastRow() > 0) fail_('request', { detail: 'not empty' });
  if (!tab.getRange(1, 1).canEdit()) fail_('protected', { column: names[0] });
  if (names.length > tab.getMaxColumns()) tab.insertColumnsAfter(tab.getMaxColumns(), names.length - tab.getMaxColumns());
  tab.getRange(1, 1, 1, names.length).setValues([names.map(function (n) { return quote_(n) ? "'" + n : n; })]).setFontWeight('bold');
  SpreadsheetApp.flush();
  notes.setUndo(q.sheet, { cells: [] });
  return info_(q, ss);
}
