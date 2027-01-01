'use strict';
// An in-memory Google Sheets for tests/sheet-script.test.cjs: runs the real jarvis-sheet.gs in a node vm with the Apps Script services it
// uses. It copies what Google does where a mistake could hide: setValue() reads texts like typing, dates are numbers with a date
// format, writes fail late (at flush or the next read), a call that is not faked here throws, and every service call is counted.
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const SCRIPT = path.join(__dirname, '..', '..', 'android', 'app', 'src', 'main', 'assets', 'jarvis-sheet.gs');
const DAY = 86400000, EPOCH = Date.UTC(1899, 11, 30);
const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
const WEEKDAYS = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
const two = (n) => String(n).padStart(2, '0');

// ---- time zones: a sheet keeps "wall clock" days; scripts see instants
function wall(ms, zone) {
  const p = Object.fromEntries(new Intl.DateTimeFormat('en-US', { timeZone: zone, hourCycle: 'h23', year: 'numeric', month: 'numeric', day: 'numeric', hour: 'numeric', minute: 'numeric', second: 'numeric' })
    .formatToParts(new Date(ms)).map((x) => [x.type, +x.value]));
  return Date.UTC(p.year, p.month - 1, p.day, p.hour, p.minute, p.second);
}
function instant(wallMs, zone) {
  let ms = wallMs;
  for (let i = 0; i < 3; i++) ms += wallMs - wall(ms, zone);
  return ms;
}
const serial = (y, m, d) => (Date.UTC(y, m - 1, d) - EPOCH) / DAY;
const isDateFormat = (f) => /[dyh]|mm/i.test(f.replace(/"[^"]*"/g, ''));

// ---- what Sheets does with typed text
function typed(text, locale) {
  const t = text.trim(), us = locale === 'en_US';
  let m;
  if (/^(true|false)$/i.test(t)) return { v: /^true$/i.test(t) };
  if (/^[+-]?\d+(\.\d+)?(e[+-]?\d+)?$/i.test(t)) return { v: Number(t) };
  if (/^[+-]?\d{1,3}(,\d{2,3})+(\.\d+)?$/.test(t)) return { v: Number(t.replace(/,/g, '')), fmt: /\./.test(t) ? '#,##0.00' : '#,##0' };
  if ((m = /^([₹$])\s?([\d,]+(\.\d+)?)$/.exec(t))) return { v: Number(m[2].replace(/,/g, '')), fmt: `"${m[1]}"#,##0` };
  if ((m = /^(\d+(\.\d+)?)\s?%$/.exec(t))) return { v: m[1] / 100, fmt: '0%' };
  if ((m = /^(\d{1,2}):(\d\d)(?::(\d\d))?\s?([ap]m)?$/i.exec(t))) {
    const h = m[4] ? (m[1] % 12) + (/p/i.test(m[4]) ? 12 : 0) : +m[1];
    return { v: (h * 3600 + m[2] * 60 + +(m[3] || 0)) / 86400, fmt: 'h:mm' };
  }
  const date = (y, mo, d) => (mo >= 1 && mo <= 12 && d >= 1 && d <= 31 ? { v: serial(y < 100 ? 2000 + y : y, mo, d), fmt: us ? 'm/d/yyyy' : 'dd/mm/yyyy' } : null);
  if ((m = /^(\d{4})[-/](\d{1,2})[-/](\d{1,2})$/.exec(t))) return date(+m[1], +m[2], +m[3]);
  if ((m = /^(\d{1,2})[-/](\d{1,2})(?:[-/](\d{2}|\d{4}))?$/.exec(t))) return us ? date(+(m[3] || 2027), +m[1], +m[2]) : date(+(m[3] || 2027), +m[2], +m[1]);
  const mon = (s) => MONTHS.findIndex((n) => n.toLowerCase().startsWith(s.toLowerCase())) + 1;
  if ((m = /^(\d{1,2})[ -]([a-z]{3,9})(?:[ -](\d{2,4}))?$/i.exec(t)) && mon(m[2])) return date(+(m[3] || 2027), mon(m[2]), +m[1]);
  if ((m = /^([a-z]{3,9}) (\d{1,2})(?:,? (\d{4}))?$/i.exec(t)) && mon(m[1])) return date(+(m[3] || 2027), mon(m[1]), +m[2]);
  return null;
}

function show(v, fmt, locale) {
  if (v === '' || v === null) return '';
  if (typeof v === 'boolean') return v ? 'TRUE' : 'FALSE';
  if (typeof v === 'string') return v;
  if (fmt && isDateFormat(fmt)) {
    const d = new Date(Math.round(EPOCH + v * DAY));
    return fmt.replace(/yyyy|yy|mmmm|mmm|dddd|ddd|dd|d|hh|h:mm|h|mm|m|"[^"]*"/gi, (k) => ({
      yyyy: d.getUTCFullYear(), yy: String(d.getUTCFullYear()).slice(2), mmmm: MONTHS[d.getUTCMonth()], mmm: MONTHS[d.getUTCMonth()].slice(0, 3),
      dddd: WEEKDAYS[d.getUTCDay()], ddd: WEEKDAYS[d.getUTCDay()].slice(0, 3), dd: two(d.getUTCDate()), d: d.getUTCDate(), mm: two(d.getUTCMonth() + 1), m: d.getUTCMonth() + 1,
      'h:mm': `${d.getUTCHours()}:${two(d.getUTCMinutes())}`, hh: two(d.getUTCHours()), h: d.getUTCHours()
    })[k.toLowerCase()] ?? k.replace(/"/g, ''));
  }
  const grouped = (n, digits) => n.toLocaleString(locale === 'en_IN' ? 'en-IN' : 'en-US', { minimumFractionDigits: digits, maximumFractionDigits: digits });
  if (fmt && /%$/.test(fmt)) return `${Math.round(v * 100)}%`;
  if (fmt && /#,##0/.test(fmt)) return (/"([^"]*)"/.exec(fmt) || ['', ''])[1] + grouped(v, /\.00/.test(fmt) ? 2 : 0);
  if (fmt === '0.00') return v.toFixed(2);
  return String(v);
}

// ---- formulas are kept as R1C1, like getFormulasR1C1() gives them
const letters = (c) => (c > 26 ? letters(Math.floor((c - 1) / 26)) : '') + String.fromCharCode(65 + ((c - 1) % 26));
const number = (s) => [...s].reduce((n, ch) => n * 26 + ch.charCodeAt(0) - 64, 0);
const outsideQuotes = (f, fn) => f.split(/("[^"]*")/).map((part, i) => (i % 2 ? part : fn(part))).join('');
const toR1C1 = (f, r, c) => outsideQuotes(f, (s) => s.replace(/(\$?)\b([A-Z]{1,2})(\$?)(\d+)\b/g, (_, ca, col, ra, row) => `R${ra ? row : `[${row - r}]`}C${ca ? number(col) : `[${number(col) - c}]`}`));
const REF = /R(\[-?\d+\]|\d+)C(\[-?\d+\]|\d+)/g;
const at = (part, here) => (part[0] === '[' ? here + +part.slice(1, -1) : +part);
const toA1 = (f, r, c) => outsideQuotes(f, (s) => s.replace(REF, (_, row, col) => `${col[0] === '[' ? '' : '$'}${letters(at(col, c))}${row[0] === '[' ? '' : '$'}${at(row, r)}`));

class Sheet {
  constructor(world, file, spec, id) {
    Object.assign(this, { world, file, name: spec.name || 'Sheet1', hidden: !!spec.hidden, type: spec.type || 'GRID', id, maxRows: spec.maxRows || 1000, maxCols: spec.maxCols || 26, locked: spec.locked || (() => false), cells: [] });
    (spec.rows || []).forEach((row, r) => row.forEach((x, c) => this.seed(r + 1, c + 1, x)));
    for (const [where, rule] of Object.entries(spec.rules || {})) { // {"C2:C10": {list: [...]}}
      const [, a, r1, , r2] = /^([A-Z]+)(\d+)(:[A-Z]+(\d+))?$/.exec(where);
      for (let r = +r1; r <= +(r2 || r1); r++) this.cell(r, number(a)).rule = rule;
    }
  }
  /** A cell of a test sheet: a value, "=formula", {d:"2027-01-01"}, {v, fmt}, null for blank. */
  seed(r, c, x) {
    if (x === null || x === undefined || x === '') return;
    const cell = this.cell(r, c);
    if (typeof x === 'object' && !Array.isArray(x)) {
      if (x.fmt) cell.fmt = x.fmt;
      if (x.d) { const [y, m, d] = x.d.split('-').map(Number); cell.v = serial(y, m, d) + (x.time || 0); cell.fmt = x.fmt || (this.file.locale === 'en_US' ? 'm/d/yyyy' : 'dd/mm/yyyy'); return; }
      x = x.v;
      if (x === undefined) return;
    }
    if (typeof x === 'string' && x[0] === '=') cell.f = toR1C1(x, r, c); else cell.v = x;
  }
  cell(r, c) { const row = (this.cells[r] ||= []); return (row[c] ||= { v: '', f: '', fmt: '', rule: null, bold: false }); }
  peek(r, c) { return (this.cells[r] && this.cells[r][c]) || { v: '', f: '', fmt: '', rule: null, bold: false }; }
  /** The raw result of a cell: number, text, boolean or ''. */
  value(r, c, depth = 0) {
    const x = this.peek(r, c);
    if (!x.f) return x.v;
    if (depth > 200) return '#REF!';
    const get = (row, col) => this.value(row, col, depth + 1);
    const js = outsideQuotes(x.f.slice(1), (s) => s
      .replace(/R(\[-?\d+\]|\d+)C(\[-?\d+\]|\d+):R(\[-?\d+\]|\d+)C(\[-?\d+\]|\d+)/g, (_, a, b, d, e) => `many(${at(a, r)},${at(b, c)},${at(d, r)},${at(e, c)})`)
      .replace(REF, (_, a, b) => `get(${at(a, r)},${at(b, c)})`).replace(/<>/g, '!=').replace(/([^<>!])=/g, '$1=='));
    try {
      const many = (r1, c1, r2, c2) => { const out = []; for (let i = r1; i <= r2; i++) for (let j = c1; j <= c2; j++) out.push(get(i, j)); return out; };
      const fn = { get, many, SUM: (...a) => a.flat().filter((v) => typeof v === 'number').reduce((p, q) => p + q, 0), IF: (a, b, d) => (a ? b : d), ROW: () => r, TODAY: () => this.world.today, UPPER: (s) => String(s).toUpperCase(), ARRAYFORMULA: () => '' };
      return new Function(...Object.keys(fn), `return (${js});`)(...Object.values(fn));
    } catch (e) { return '#ERROR!'; } // like a broken formula in a real sheet
  }
  shown(r, c) { return show(this.value(r, c), this.peek(r, c).fmt, this.file.locale); }
  used(pick) { let last = 0; this.cells.forEach((row, r) => row && row.forEach((x, c) => { if (x && (x.f || x.v !== '')) last = Math.max(last, pick(r, c)); })); return last; }
  /** Plain view for tests: shown texts of the used part, a formula as "=...". */
  grid() {
    const out = [];
    for (let r = 1; r <= this.used((x) => x); r++) { const row = []; for (let c = 1; c <= this.used((x, y) => y); c++) row.push(this.shown(r, c)); out.push(row); }
    return out;
  }
  insertBefore(r) {
    const move = (row) => (row >= r ? row + 1 : row);
    this.cells.forEach((row, r0) => row && row.forEach((x) => {
      if (x && x.f) x.f = outsideQuotes(x.f, (s) => s.replace(REF, (_, a, b) => `R${a[0] === '[' ? `[${move(at(a, r0)) - move(r0)}]` : move(+a)}C${b}`));
    }));
    while (this.cells.length < r) this.cells.push(undefined);
    this.cells.splice(r, 0, undefined);
    this.maxRows++;
  }
}

/** Real errors of a write show up at flush() or the next read, not at the setValue() that caused them. */
function makeWorld({ files = {}, now = '2027-01-01T05:00:00Z', atReadsFormulas = false } = {}) {
  const w = { calls: {}, total: 0, log: [], props: {}, cache: {}, lockBusy: false, lockHeld: false, late: null, hiccups: 0, books: {}, today: 0 };
  const count = (name) => { w.calls[name] = (w.calls[name] || 0) + 1; w.total++; };
  /** Only what is listed exists; anything else is a mistake in the script or a gap in this fake, so it throws. */
  const strict = (name, methods, constants = {}) => new Proxy(methods, {
    get(target, key) {
      if (typeof key === 'symbol' || key === 'toJSON') return undefined;
      if (key in constants) return constants[key];
      if (!Object.hasOwn(target, key)) throw new TypeError(`${name}.${key} is not faked`);
      return (...args) => { count(`${name}.${key}`); return target[key](...args); };
    }
  });
  const settle = () => { const e = w.late; w.late = null; if (e) throw e; };
  const fail = (text) => { w.late ||= new Error(text); };

  const rangeOf = (s, r, c, nr = 1, nc = 1) => {
    if (![r, c, nr, nc].every((n) => Number.isInteger(n) && n >= 1)) throw new Error('The parameters do not match the method signature for SpreadsheetApp.Sheet.getRange.');
    if (r + nr - 1 > s.maxRows || c + nc - 1 > s.maxCols) throw new Error('The coordinates of the range are outside the dimensions of the sheet.');
    const grid = (fn) => { settle(); return sandboxCopy(Array.from({ length: nr }, (_, i) => Array.from({ length: nc }, (_, j) => fn(r + i, c + j)))); };
    const each = (fn) => { for (let i = 0; i < nr; i++) for (let j = 0; j < nc; j++) { if (s.locked(r + i, c + j)) fail('You are trying to edit a protected cell or object.'); else fn(s.cell(r + i, c + j), r + i, c + j); } return range; };
    const scriptValue = (r0, c0) => {
      const v = s.value(r0, c0), fmt = s.peek(r0, c0).fmt;
      return typeof v === 'number' && fmt && isDateFormat(fmt) ? new w.Date(instant(Math.round(EPOCH + v * DAY), s.file.zone)) : v;
    };
    const write = (cell, r0, c0, v) => {
      let next;
      if (Object.prototype.toString.call(v) === '[object Date]') next = { v: (wall(v.getTime(), s.file.zone) - EPOCH) / DAY, fmt: s.file.locale === 'en_US' ? 'm/d/yyyy' : 'dd/mm/yyyy' };
      else if (typeof v === 'number' || typeof v === 'boolean') next = { v };
      else if (typeof v !== 'string') throw new Error(`The parameters (${typeof v}) do not match the method signature for SpreadsheetApp.Range.setValue.`);
      else if (cell.fmt === '@' && !(atReadsFormulas && /^['=]/.test(v))) next = { v };
      else if (v[0] === "'") next = { v: v.slice(1) };
      else if (v[0] === '=' && v.length > 1) next = { f: toR1C1(v, r0, c0) };
      else next = typed(v, s.file.locale) || (v[0] === '+' ? { f: toR1C1('=' + v, r0, c0) } : { v });
      const rule = cell.rule;
      if (rule && !rule.warn) {
        const text = show(next.v ?? '', next.fmt, s.file.locale), list = rule.list || (rule.range && rule.range());
        if (next.v !== '' && (list ? !list.some((x) => String(x) === text || x === next.v) : rule.check ? typeof next.v !== 'boolean' && !(rule.boxes || []).includes(next.v) : rule.number && typeof next.v !== 'number')) {
          return fail(`The data you entered in cell ${letters(c0)}${r0} violates the data validation rules set on this cell.`);
        }
      }
      cell.v = next.f ? '' : next.v; cell.f = next.f || '';
      if (next.fmt && !cell.fmt) cell.fmt = next.fmt;
    };
    const range = strict('Range', {
      getValues: () => grid(scriptValue),
      getDisplayValues: () => grid((a, b) => s.shown(a, b)),
      getFormulas: () => grid((a, b) => toA1(s.peek(a, b).f, a, b)),
      getFormulasR1C1: () => grid((a, b) => s.peek(a, b).f),
      getNumberFormats: () => grid((a, b) => s.peek(a, b).fmt || 'General'),
      getNumberFormat: () => { settle(); return s.peek(r, c).fmt || 'General'; },
      getDataValidations: () => grid((a, b) => ruleObject(s.peek(a, b).rule)),
      canEdit: () => { for (let i = 0; i < nr; i++) for (let j = 0; j < nc; j++) if (s.locked(r + i, c + j)) return false; return true; },
      setNumberFormat: (f) => each((x) => { x.fmt = f === 'General' ? '' : f; }),
      setFontWeight: (f) => each((x) => { x.bold = f === 'bold'; }),
      setValue: (v) => each((x, a, b) => write(x, a, b, v)),
      setValues: (rows) => {
        if (rows.length !== nr || rows.some((row) => row.length !== nc)) throw new Error('The number of rows or columns in the data does not match the range.');
        return each((x, a, b) => write(x, a, b, rows[a - r][b - c]));
      },
      setFormulaR1C1: (f) => each((x) => { x.v = ''; x.f = f; }),
      clearContent: () => each((x) => { x.v = ''; x.f = ''; }),
      copyTo: (to, type, transposed) => { if (transposed !== false) throw new Error('not faked: transposed'); to.__paste(type, (i, j) => s.peek(r + i, c + j)); },
      __paste: (type, from) => { each((x, a, b) => { const y = from(a - r, b - c); if (type === 'PASTE_FORMAT') { x.fmt = y.fmt; x.bold = y.bold; } else if (type === 'PASTE_DATA_VALIDATION') x.rule = y.rule; else throw new Error('not faked: ' + type); }); }
    });
    return range;
  };
  const ruleObject = (rule) => rule && strict('DataValidation', {
    getCriteriaType: () => (rule.list ? 'VALUE_IN_LIST' : rule.range ? 'VALUE_IN_RANGE' : rule.check ? 'CHECKBOX' : 'NUMBER_GREATER_THAN'),
    getCriteriaValues: () => sandboxCopy(rule.list ? [[...rule.list], true] : rule.range ? [{ getValues: () => rule.range().map((v) => [v]) }, true] : rule.check ? [...(rule.boxes || [])] : [0])
  });
  const sheetObject = (s) => (s.object ||= strict('Sheet', {
    getName: () => s.name, isSheetHidden: () => s.hidden, getType: () => s.type, getSheetId: () => s.id,
    getLastRow: () => { settle(); return s.used((r) => r); }, getLastColumn: () => { settle(); return s.used((r, c) => c); },
    getMaxRows: () => s.maxRows, getMaxColumns: () => s.maxCols,
    getRange: (r, c, nr, nc) => rangeOf(s, r, c, nr, nc),
    insertRowAfter: (r) => { if (s.noInsert) throw new Error('You are trying to edit a protected cell or object.'); s.insertBefore(r + 1); },
    insertRowBefore: (r) => { if (s.noInsert) throw new Error('You are trying to edit a protected cell or object.'); s.insertBefore(r); },
    insertColumnsAfter: (c, n) => { s.maxCols += n; }
  }));
  const bookObject = (b) => strict('Spreadsheet', {
    getName: () => b.title, getUrl: () => `https://docs.google.com/spreadsheets/d/${b.id}/edit`, getSheets: () => sandboxCopy(b.sheets.map(sheetObject)),
    getSpreadsheetLocale: () => b.locale, getSpreadsheetTimeZone: () => b.zone
  });
  // Arrays as the script's own (same realm), like the real ones.
  const sandboxCopy = (list) => w.Array.from(list, (x) => (Array.isArray(x) ? sandboxCopy(x) : x));

  for (const [id, f] of Object.entries(files)) {
    if (f === 'excel') { w.books[id] = 'excel'; continue; }
    const b = (w.books[id] = { id, title: f.title || 'My sheet', locale: f.locale || 'en_IN', zone: f.zone || 'Asia/Kolkata', sheets: [] });
    b.sheets = (f.tabs || [f]).map((tab, i) => new Sheet(w, b, tab, i * 1111));
  }
  w.sheet = (id, i = 0) => w.books[id].sheets[i];

  const store = {
    getProperty: (k) => (Object.hasOwn(w.props, k) ? w.props[k] : null),
    getProperties: () => ({ ...w.props }),
    deleteProperty: (k) => { delete w.props[k]; },
    setProperty: (k, v) => { store.setProperties({ [k]: v }); },
    setProperties: (all) => {
      const next = { ...w.props };
      for (const [k, v] of Object.entries(all)) {
        if (typeof v !== 'string') throw new Error('not a text');
        if (Buffer.byteLength(v) > 9 * 1024 || w.propsFull) throw new Error('You have exceeded the property storage quota. Please remove some properties and try again.');
        next[k] = v;
      }
      if (Object.entries(next).reduce((n, [k, v]) => n + k.length + Buffer.byteLength(v), 0) > 500 * 1024) throw new Error('You have exceeded the property storage quota.');
      w.props = next;
    }
  };
  const format = (date, zone, f) => { const d = new Date(wall(date.getTime(), zone)); return f.replace(/yyyy|MM|dd|M|d/g, (k) => ({ yyyy: d.getUTCFullYear(), MM: two(d.getUTCMonth() + 1), dd: two(d.getUTCDate()), M: d.getUTCMonth() + 1, d: d.getUTCDate() })[k]); };
  const sandbox = {
    console: { log: (...a) => w.log.push(a.join(' ')), warn: (...a) => w.log.push(a.join(' ')) },
    SpreadsheetApp: strict('SpreadsheetApp', {
      openById: (id) => {
        if (w.hiccups > 0) { w.hiccups--; throw new Error(`Service Spreadsheets timed out while accessing document with id ${id}.`); }
        if (!w.books[id]) throw new Error('You do not have permission to access the requested document.');
        if (w.books[id] === 'excel') throw new Error(`Service Spreadsheets failed while accessing document with id ${id}.`);
        return bookObject(w.books[id]);
      },
      getActiveSpreadsheet: () => null,
      flush: () => settle()
    }, {
      SheetType: { GRID: 'GRID', OBJECT: 'OBJECT' }, CopyPasteType: { PASTE_FORMAT: 'PASTE_FORMAT', PASTE_DATA_VALIDATION: 'PASTE_DATA_VALIDATION' },
      DataValidationCriteria: { CHECKBOX: 'CHECKBOX', VALUE_IN_LIST: 'VALUE_IN_LIST', VALUE_IN_RANGE: 'VALUE_IN_RANGE' }
    }),
    PropertiesService: strict('PropertiesService', { getScriptProperties: () => strict('Properties', store) }),
    CacheService: strict('CacheService', { getScriptCache: () => strict('Cache', {
      get: (k) => w.cache[k] ?? null,
      put: (k, v, seconds) => { if (k.length > 250 || v.length > 100 * 1024 || seconds > 21600) throw new Error('Argument too large: value'); w.cache[k] = v; }
    }) }),
    LockService: strict('LockService', { getScriptLock: () => strict('Lock', {
      tryLock: (ms) => { if (!(ms > 0)) throw new Error('no time'); if (w.lockBusy) return false; if (w.lockHeld) throw new Error('locked twice'); return (w.lockHeld = true); },
      releaseLock: () => { w.lockHeld = false; }
    }) }),
    ContentService: strict('ContentService', {
      createTextOutput: (text) => { const out = { text, type: 'TEXT', setMimeType: (t) => { out.type = t; return out; } }; return out; }
    }, { MimeType: { JSON: 'JSON', TEXT: 'TEXT' } }),
    Utilities: strict('Utilities', {
      formatDate: format,
      parseDate: (text, zone, f) => {
        const m = /^(\d{4})-(\d{1,2})-(\d{1,2})$/.exec(text);
        if (!m || !['yyyy-MM-dd', 'yyyy-M-d'].includes(f)) throw new Error(`Cannot parse "${text}"`);
        return new w.Date(instant(Date.UTC(+m[1], m[2] - 1, +m[3]), zone));
      }
    })
  };
  vm.createContext(sandbox);
  w.Date = vm.runInContext('Date', sandbox);
  w.Array = vm.runInContext('Array', sandbox);
  w.context = sandbox;
  w.today = (Date.parse(now.slice(0, 10)) - EPOCH) / DAY;
  vm.runInContext(fs.readFileSync(SCRIPT, 'utf8'), sandbox, { filename: 'jarvis-sheet.gs' });

  let id = 0;
  w.key = 'a1b2c3d4'.repeat(8);
  /** What the phone does: POST the JSON, read the JSON. */
  w.post = (body) => {
    w.calls = {}; w.total = 0;
    const out = sandbox.doPost({ postData: { contents: typeof body === 'string' ? body : JSON.stringify(body) } });
    if (out.type !== 'JSON') throw new Error('not JSON');
    if (w.lockHeld) throw new Error('the lock was not released');
    if (w.late) throw new Error('a write was never flushed: ' + w.late.message);
    return JSON.parse(out.text);
  };
  w.ask = (what, extra = {}) => w.post({ v: 1, key: w.key, id: `job-${++id}`, do: what, sheet: Object.keys(files)[0], tab: '', date: now.slice(0, 10), ...extra });
  return w;
}

module.exports = { makeWorld, SCRIPT };
