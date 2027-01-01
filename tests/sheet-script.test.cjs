'use strict';
// The Google Sheets helper (android/app/src/main/assets/jarvis-sheet.gs) against an in-memory Google Sheets: every command, every
// error code, and the kinds of sheets people really have. No network.
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { makeWorld, SCRIPT } = require('./helpers/fake-sheets.cjs');

const ID = '1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789abcdefg', EXCEL = '1RgRpia4esAR9xXsoxs5xDZRlySzvGpsW';
const D = (d, more) => ({ d, ...more });
const book = (rows, more = {}) => ({ [ID]: { title: 'Shop', rows, ...more } });
const world = (rows, more, options) => makeWorld({ files: book(rows, more), ...options });
const shop = (more) => world([['Date', 'Sales', 'Notes'], [D('2026-12-30'), 3000, 'ok'], [D('2026-12-31'), { v: 4000, fmt: '#,##0' }, 'slow']], more);
const ok = (a) => { assert.equal(a.ok, true, JSON.stringify(a)); return a; };
const err = (a, code) => { assert.equal(a.ok, false, JSON.stringify(a)); assert.equal(a.error, code, JSON.stringify(a)); return a; };
/** All cells with anything in them: what they hold, their format and rule. */
const snapshot = (w) => JSON.stringify(w.sheet(ID).cells.flatMap((row, r) => (row || []).flatMap((x, c) => (x && (x.f || x.v !== '' || x.fmt || x.rule) ? [[r, c, x]] : []))));

// ---------------------------------------------------------------- pairing and requests

test('the first phone pairs, later only its key is let in, forgetPhone() frees it', () => {
  const w = shop();
  assert.deepEqual(w.ask('hello'), { ok: true, v: 1 });
  assert.equal(w.props.key, w.key);
  assert.deepEqual(w.ask('hello'), { ok: true, v: 1 });
  const other = 'f'.repeat(64);
  assert.deepEqual(w.ask('hello', { key: other }), { ok: false, error: 'key' });
  err(w.ask('fill', { key: other, values: { Sales: 1 } }), 'key');
  err(w.ask('hello', { key: w.key + 'x' }), 'key');
  err(w.ask('hello', { key: w.key.slice(0, 40) }), 'key');
  assert.equal(w.sheet(ID).grid().length, 3, 'a wrong key writes nothing');
  w.context.forgetPhone();
  ok(w.ask('hello', { key: other }));
  err(w.ask('hello'), 'key');
});

test('short or missing keys never pair, and the key is never logged or sent back', () => {
  const w = shop();
  for (const key of [undefined, '', 'abc', 'a'.repeat(31), 12345, null, ['a'.repeat(64)]]) err(w.ask('hello', { key }), 'key');
  assert.equal(w.props.key, undefined);
  const answers = [w.ask('hello'), w.ask('info'), w.ask('fill', { values: { Sales: 5 } }), w.ask('undo'), w.ask('nope')];
  w.context.allow(); w.context.forgetPhone();
  assert.ok(!JSON.stringify(answers).includes(w.key) && !w.log.join().includes(w.key));
});

test('bad requests get an answer, never an error page', () => {
  const w = shop();
  for (const body of ['', 'hello', '[]', 'null', '5', '"x"', 'x'.repeat(300000)]) err(w.post(body), 'request');
  assert.equal(JSON.parse(w.context.doPost().text).error, 'request');
  for (const what of ['', 'drop', 'constructor', '__proto__', undefined]) err(w.ask(what), 'request');
  err(w.ask('fill', { id: '', values: { Sales: 1 } }), 'request');
  err(w.ask('fill', { values: {} }), 'request');
  err(w.ask('fill', { values: [1] }), 'request');
  err(w.ask('fill', { values: { Sales: { a: 1 } } }), 'request');
  err(w.ask('fill', { values: { Sales: '' } }), 'request');
  err(w.ask('fill', { sheet: '../x', values: { Sales: 1 } }), 'request');
  for (const date of ['2027-02-30', 'today', '1/1/2027', '2027-13-01']) err(w.ask('read', { which: 'date', date }), 'request');
  assert.equal(w.sheet(ID).grid().length, 3);
});

test('the page in a browser shows one plain line', () => {
  assert.equal(shop().context.doGet({}).text, "KALKI's sheet helper is running. Copy this page's address into KALKI.");
});

test('sheets that cannot be opened: no access, Excel file, a hiccup at Google', () => {
  const w = makeWorld({ files: { ...book([['Date', 'Sales']]), [EXCEL]: 'excel' } });
  err(w.ask('info', { sheet: '1ZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZ' }), 'no_access');
  err(w.ask('info', { sheet: EXCEL }), 'not_sheet');
  err(w.ask('fill', { sheet: EXCEL, values: { A: 1 } }), 'not_sheet');
  w.hiccups = 1; ok(w.ask('info'));
  w.hiccups = 2; assert.match(err(w.ask('info'), 'google').detail, /timed out/);
});

test('busy when another request holds the lock; reading needs no lock', () => {
  const w = shop();
  w.ask('hello');
  w.lockBusy = true;
  err(w.ask('fill', { values: { Sales: 1 } }), 'busy');
  ok(w.ask('read', { which: 'last' }));
});

// ---------------------------------------------------------------- info, tabs, headings

test('info tells tabs, columns, kinds, choices and today', () => {
  const w = makeWorld({ files: { [ID]: { title: 'Staff', tabs: [
    { name: 'Old', hidden: true, rows: [['X']] }, { name: 'Chart', type: 'OBJECT' },
    { name: 'Jan', rows: [['Date', 'Status', 'Paid', 'Sales', 'Tax', 'Joined on'], [D('2026-12-31'), 'Present', true, 100, '=D2*0.1', D('2026-05-01')], [D('2027-01-01'), '', false, { v: 4000, fmt: '#,##0' }, '=D3*0.1']],
      rules: { 'B2:B3': { list: ['Present', 'Absent'] }, 'C2:C3': { check: true } } },
    { name: 'Feb', rows: [['Date', 'Sales']] }
  ] } } });
  const a = ok(w.ask('info'));
  assert.deepEqual(a, {
    ok: true, title: 'Staff', url: `https://docs.google.com/spreadsheets/d/${ID}/edit`, tab: 'Jan', tabs: ['Jan', 'Feb'],
    columns: [{ name: 'Date', kind: 'date' }, { name: 'Status', kind: 'text', choices: ['Present', 'Absent'] }, { name: 'Paid', kind: 'check' }, { name: 'Sales', kind: 'text' }, { name: 'Tax', kind: 'formula' }, { name: 'Joined on', kind: 'date' }],
    today: { Sales: '4,000', Tax: '400' }, rows: 2
  });
  assert.equal(ok(w.ask('info', { date: '2027-01-02' })).today, null);
  assert.equal(ok(w.ask('info', { tab: ' feb ' })).tab, 'Feb');
  assert.deepEqual(err(w.ask('info', { tab: 'March' }), 'no_tab').tabs, ['Jan', 'Feb']);
});

test('title rows above, a heading row to the right, unnamed and equal headings', () => {
  const w = world([['', 'My Shop 2027'], [], ['', 'Date', 'Sales  Amount', '', 'Sales\namount', 'Sales Amount 2'], ['', D('2027-01-01'), 5, 'stray']]);
  const a = ok(w.ask('info'));
  assert.deepEqual(a.columns.map((c) => c.name), ['Date', 'Sales Amount', 'Sales amount 2', 'Sales Amount 2 2']);
  assert.deepEqual(a.today, { 'Sales Amount': '5' });
  assert.equal(ok(w.ask('fill', { values: { 'sales  AMOUNT 2': 7 } })).row, 4);
  assert.equal(w.sheet(ID).shown(4, 5), '7');
});

test('no heading row of two texts: the first row with anything is the heading; numbers as headings are shown texts', () => {
  const w = world([[], ['Date', { v: 2027 }, 'Milk'], [D('2026-12-31'), 1, 2]]);
  assert.deepEqual(ok(w.ask('info')).columns.map((c) => c.name), ['Date', '2027', 'Milk']);
});

test('empty tab: error empty, then columns makes the headings once', () => {
  const w = world([], { maxCols: 3 });
  err(w.ask('info'), 'empty');
  err(w.ask('fill', { values: { Sales: 1 } }), 'empty');
  err(w.ask('columns', { columns: [] }), 'request');
  const a = ok(w.ask('columns', { columns: ['Date', ' Sales ', '=Cost', '2027'] }));
  assert.deepEqual(a.columns.map((c) => c.name), ['Date', 'Sales', '=Cost', '2027']);
  assert.equal(a.rows, 0);
  assert.ok(w.sheet(ID).cell(1, 2).bold && w.sheet(ID).cell(1, 3).f === '');
  err(w.ask('columns', { columns: ['A'] }), 'request');
  assert.equal(ok(w.ask('fill', { values: { Sales: 9 } })).row, 2);
  assert.deepEqual(w.sheet(ID).grid()[1], ['01/01/2027', '9', '', '']);
});

// ---------------------------------------------------------------- fill, set, new, read

test('fill adds a row for the day with the looks of the row above', () => {
  const w = shop();
  const a = ok(w.ask('fill', { values: { sales: 5000 } }));
  assert.deepEqual(a, { ok: true, row: 4, added: true, wrote: { Sales: '5,000' }, left: ['Notes'], title: 'Shop', tab: 'Sheet1' });
  assert.deepEqual(w.sheet(ID).grid()[3], ['01/01/2027', '5,000', '']);
  assert.equal(w.sheet(ID).cell(4, 1).v, w.sheet(ID).cell(3, 1).v + 1, 'a real date at midnight');
});

test('fill completes the row of the day, and conflict writes nothing', () => {
  const w = shop();
  ok(w.ask('fill', { values: { Sales: 5000 } }));
  const before = snapshot(w);
  assert.deepEqual(err(w.ask('fill', { values: { Notes: 'good day', Sales: 6000 } }), 'conflict'), { ok: false, error: 'conflict', old: { Sales: '5,000' }, row: 4 });
  assert.equal(snapshot(w), before);
  const a = ok(w.ask('fill', { values: { Notes: 'good day', Sales: 5000 } }));
  assert.deepEqual([a.row, a.added, a.wrote, a.left], [4, false, { Notes: 'good day', Sales: '5,000' }, []]);
  const b = ok(w.ask('fill', { values: { Sales: 6000 }, replace: true }));
  assert.deepEqual([b.old, b.wrote], [{ Sales: '5,000' }, { Sales: '6,000' }]);
  assert.deepEqual(ok(w.ask('fill', { values: { Sales: null, Notes: 'good day' } })).wrote, { Notes: 'good day' });
});

test('set replaces and tells the old value; adds the row when the day has none; clears on an empty value', () => {
  const w = shop();
  const a = ok(w.ask('set', { date: '2026-12-31', values: { Sales: 4500, Notes: '' } }));
  assert.deepEqual([a.row, a.added, a.old, a.wrote, a.left], [3, false, { Sales: '4,000', Notes: 'slow' }, { Sales: '4,500', Notes: '' }, ['Notes']]);
  const b = ok(w.ask('set', { values: { Sales: 1 } }));
  assert.deepEqual([b.row, b.added, b.old], [4, true, {}]);
});

test('new always adds a row; read gives the day or the last row', () => {
  const w = shop();
  assert.equal(ok(w.ask('new', { date: '2026-12-31', values: { Sales: 1 } })).row, 4);
  assert.equal(ok(w.ask('new', { date: '2026-12-31', values: { Sales: 2 } })).row, 5);
  const a = ok(w.ask('read', { which: 'date', date: '2026-12-31' }));
  assert.deepEqual([a.row, a.values], [5, { Date: '31/12/2026', Sales: '2' }]);
  assert.equal(ok(w.ask('read', { which: 'last' })).row, 5);
  err(w.ask('read', { which: 'date' }), 'no_row');
  err(world([['Name', 'Phone']]).ask('read', { which: 'last' }), 'no_row');
});

test('a sheet without dates: fill adds a row, set changes the last one', () => {
  const w = world([['Name', 'Phone', 'City'], ['Ravi', 9876543210, 'Pune']]);
  assert.equal(ok(w.ask('info')).today, null);
  assert.deepEqual(ok(w.ask('fill', { values: { Name: 'Asha', Phone: '0987654321' } })).wrote, { Name: 'Asha', Phone: '0987654321' });
  const a = ok(w.ask('set', { values: { City: 'Delhi', Name: 'Asha K' } }));
  assert.deepEqual([a.row, a.old], [3, { Name: 'Asha' }]);
  err(w.ask('read', { which: 'date' }), 'no_row');
});

test('a wrong column names it and lists the real ones; nothing is written', () => {
  const w = shop(), before = snapshot(w);
  assert.deepEqual(err(w.ask('fill', { values: { Sales: 1, Salary: 2 } }), 'no_column'), { ok: false, error: 'no_column', column: 'Salary', columns: ['Date', 'Sales', 'Notes'] });
  assert.equal(snapshot(w), before);
});

test('a date given by hand is the day the row is for', () => {
  const w = shop();
  assert.equal(ok(w.ask('fill', { values: { Date: '31 Dec 2026', Sales: 4000 } })).row, 3);
  assert.equal(ok(w.ask('fill', { values: { Date: '2027-01-05', Sales: 7 } })).row, 4);
  assert.equal(w.sheet(ID).shown(4, 1), '05/01/2027');
  err(w.ask('fill', { values: { Date: 'whenever', Sales: 1 } }), 'request');
});

// ---------------------------------------------------------------- finding the day

test('every way of writing a date as text is found, and a new day is written the same way', () => {
  const styles = [ // [30 Dec, 31 Dec] as in the sheet, what 1 Jan 2027 must become, locale
    ['2026-12-30', '2026-12-31', '2027-01-01'], ['30/12/2026', '31/12/2026', '01/01/2027'], ['9/12/2026', '31/12/2026', '1/1/2027'], ['30-12-26', '31-12-26', '01-01-27'],
    ['30.12.2026', '31.12.2026', '01.01.2027'], ['30 Dec', '31 Dec', '1 Jan'], ['09 Dec 2026', '31 Dec 2026', '01 Jan 2027'], ['30 December 2026', '31 December 2026', '1 January 2027'],
    ['Dec 30', 'Dec 31', 'Jan 1'], ['December 30, 2026', 'December 31, 2026', 'January 1, 2027'], ['30th Dec', '31st Dec', '1st Jan'], ['Wed 30 DEC 2026', 'Thu 31 DEC 2026', 'Fri 1 JAN 2027'],
    ['30-Dec-26', '31-Dec-26', '1-Jan-27'], ['30/12', '31/12', '01/01'], ['12/30/2026', '12/31/2026', '01/01/2027', 'en_US'], ['12/9/26', '12/31/26', '1/1/27', 'en_US']
  ];
  for (const [a, b, c, locale = 'en_IN'] of styles) {
    const w = world([['Date', 'Sales'], [a, 1], [b, '']], { locale });
    assert.equal(ok(w.ask('fill', { date: '2026-12-31', values: { Sales: 2 } })).row, 3, b);
    assert.equal(ok(w.ask('fill', { values: { Sales: 3 } })).row, 4, b);
    assert.equal(w.sheet(ID).cell(4, 1).v, c, `${b} -> ${c}: kept as text`);
    assert.equal(ok(w.ask('fill', { values: { Sales: 3 } })).row, 4, `${c} is found again`);
  }
});

test('day first in India, month first in America, and a day over 12 settles it', () => {
  const rows = [['Date', 'Sales'], ['02/01/2027', 1], ['01/02/2027', 2], ['1/25/2027', 3]];
  const row = (locale, date) => ok(world(rows, { locale }).ask('read', { which: 'date', date })).row;
  assert.deepEqual([row('en_IN', '2027-01-02'), row('en_IN', '2027-02-01'), row('en_IN', '2027-01-25')], [2, 3, 4]);
  assert.deepEqual([row('en_US', '2027-02-01'), row('en_US', '2027-01-02'), row('en_US', '2027-01-25')], [2, 3, 4]);
});

test('texts that are no dates', () => {
  const w = world([['Date', 'Sales'], ['x', 1]]);
  const read = (s) => JSON.stringify(w.context.readDay_(s, false));
  for (const s of ['1.5', '5', '10 20 30', '12/2026/1', '45/45/2027', 'Jan 2027', 'March', 'May be 5', '5 shirts', '1/2/3/4', '01/01/202', 'Monday', '=1/1/2027', '12:30']) assert.equal(read(s), 'null', s);
});

test("a real date counts in the sheet's own time zone, with or without a time; the last match wins", () => {
  for (const zone of ['Asia/Kolkata', 'America/New_York', 'Pacific/Auckland', 'UTC']) {
    const w = world([['Timestamp', 'Sales'], [D('2026-12-31', { time: 0.999 }), 1], [D('2027-01-01'), 2], [D('2027-01-01', { time: 0.99 }), 3], [D('2027-01-02'), 4]], { zone });
    assert.equal(ok(w.ask('read', { which: 'date' })).row, 4, zone);
    assert.equal(ok(w.ask('fill', { date: '2027-01-03', values: { Sales: 5 } })).row, 6);
    assert.equal(w.sheet(ID).cell(6, 1).v % 1, 0, `${zone}: midnight`);
    assert.equal(w.sheet(ID).cell(6, 1).v, w.sheet(ID).cell(5, 1).v + 1);
  }
});

test('which column is the date', () => {
  const row = (rows, want) => { const w = world(rows); const a = ok(w.ask('new', { values: { Sales: 1 } })); assert.equal(w.sheet(ID).shown(a.row, want), '01/01/2027', JSON.stringify(rows[0])); };
  row([['Due date', 'Sales', 'Date'], [D('2027-01-05'), 1, D('2026-12-31')]], 3);
  for (const name of ['DATE', 'Dt.', 'Day', 'Din', 'Tareekh', 'Tedi', 'Sale Date', 'Date (dd/mm)', '\u0924\u093e\u0930\u0940\u0916']) row([['Sales', name]], 2);
  row([['Sales', 'When'], [1, D('2026-12-31')], [2, D('2026-12-30')]], 2);
  row([['', 'Sales', 'Notes'], [D('2026-12-30'), 1], [D('2026-12-31'), 2]], 1);
  for (const head of [['Update', 'Sales'], ['Due date', 'Sales'], ['Day', 'Sales']]) {
    const w = world([head, [head[0] === 'Day' ? 'Monday' : head[0] === 'Update' ? 'all fine' : D('2027-01-09'), 1]]);
    const a = ok(w.ask('new', { values: { Sales: 1 } }));
    assert.equal(w.sheet(ID).shown(a.row, 1), '', head[0]);
  }
});

test('first row under the headings gets a real date, also when the column is plain text', () => {
  const w = world([['Date', 'Sales'], [{ fmt: '@' }]]);
  ok(w.ask('fill', { values: { Sales: 1 } }));
  assert.deepEqual([typeof w.sheet(ID).cell(2, 1).v, w.sheet(ID).shown(2, 1)], ['number', '01/01/2027']);
});

test('a month of dates written in advance: the row of the day is filled, not a new one', () => {
  const rows = [['Date', 'Sales']];
  for (let i = 1; i <= 31; i++) rows.push([D(`2027-01-${String(i).padStart(2, '0')}`), '']);
  assert.deepEqual([ok(world(rows).ask('fill', { date: '2027-01-09', values: { Sales: 1 } }))].map((a) => [a.row, a.added]), [[10, false]]);
  const w = world([['Date', 'Sales'], [D('2027-01-01')], ...Array.from({ length: 30 }, (_, i) => [{ v: `=A${i + 2}+1`, fmt: 'dd/mm/yyyy' }])]);
  assert.deepEqual([ok(w.ask('fill', { date: '2027-01-09', values: { Sales: 1 } }))].map((a) => [a.row, a.added]), [[10, false]]);
});

test('a date formula in the new row stays when it gives the day, else the real day is written', () => {
  const stamp = (r) => ({ v: `=IF(B${r}="","",TODAY())`, fmt: 'dd/mm/yyyy' });
  const w = world([['Date', 'Sales'], [D('2026-12-31'), 1], [stamp(3)], [stamp(4)]]);
  assert.equal(ok(w.ask('fill', { values: { Sales: 5 } })).row, 3);
  assert.ok(w.sheet(ID).cell(3, 1).f, 'kept');
  assert.equal(ok(w.ask('fill', { date: '2027-01-07', values: { Sales: 6 } })).row, 4);
  assert.equal(w.sheet(ID).shown(4, 1), '07/01/2027');
  ok(w.ask('undo'));
  assert.ok(w.sheet(ID).cell(4, 1).f, 'the formula is back');
});

// ---------------------------------------------------------------- formulas, totals, checkboxes, choices

test('formula columns are copied into a new row, and cannot be written', () => {
  const w = world([['Date', 'Qty', 'Price', 'Total', 'Tax'], [D('2026-12-31'), 2, 10, '=B2*C2', '=D2*$G$1', '', { v: 0.5 }]]);
  const a = ok(w.ask('fill', { values: { Qty: 3, Price: 20 } }));
  assert.deepEqual([w.sheet(ID).grid()[2], a.left], [['01/01/2027', '3', '20', '60', '0', '', ''], []]);
  const before = snapshot(w);
  assert.equal(err(w.ask('set', { values: { Price: 1, Total: 5 } }), 'protected').column, 'Total');
  assert.equal(snapshot(w), before);
});

test('formulas filled down to row 1000 do not count as used rows, and stay', () => {
  const rows = [['Date', 'Qty', 'Price', 'Total'], [D('2026-12-31'), 2, 10, '=B2*C2']];
  for (let r = 3; r <= 1000; r++) rows.push(['', '', '', `=IF(B${r}="","",B${r}*C${r})`]);
  const w = world(rows), a = ok(w.ask('fill', { values: { Qty: 3, Price: 20 } }));
  assert.deepEqual([a.row, w.sheet(ID).shown(3, 4)], [3, '60']);
  assert.match(w.sheet(ID).cell(3, 4).f, /^=IF/);
  ok(w.ask('undo'));
  assert.match(w.sheet(ID).cell(3, 4).f, /^=IF/, 'undo leaves the formulas that were there');
  assert.equal(ok(w.ask('info')).rows, 1);
});

test('one ARRAYFORMULA for a whole column is not copied down', () => {
  const w = world([['Date', 'Sales', 'Double'], [D('2026-12-31'), 5, '=ARRAYFORMULA(B2:B9)']]);
  assert.equal(ok(w.ask('info')).columns[2].kind, 'formula');
  ok(w.ask('fill', { values: { Sales: 1 } }));
  assert.equal(w.sheet(ID).cell(3, 3).f, '');
});

test('a typed sum like =200+300 is a value, not a formula column', () => {
  const w = world([['Date', 'Sales', 'Notes'], [D('2027-01-01'), '=200+300']]);
  assert.equal(ok(w.ask('info')).columns[1].kind, 'text');
  assert.deepEqual(ok(w.ask('set', { values: { Sales: 600 } })).old, { Sales: '500' });
  ok(w.ask('undo'));
  assert.equal(w.sheet(ID).cell(2, 2).f, '=200+300');
  assert.equal(ok(w.ask('fill', { date: '2027-01-02', values: { Sales: 1 } })).row, 3);
});

test('a Total row at the end stays the last row and counts the new one', () => {
  const w = world([['Date', 'Sales'], [D('2026-12-30'), 1], [D('2026-12-31'), 2], ['Total', '=SUM(B2:B3)'], ['', '']]);
  const a = ok(w.ask('fill', { values: { Sales: 10 } }));
  assert.equal(a.row, 4);
  assert.deepEqual(w.sheet(ID).grid().slice(3), [['01/01/2027', '10'], ['Total', '13']]);
  assert.equal(ok(w.ask('read', { which: 'last' })).row, 4);
  ok(w.ask('undo'));
  assert.deepEqual(w.sheet(ID).grid().slice(3), [['', ''], ['Total', '3']]);
  assert.equal(ok(w.ask('fill', { values: { Sales: 20 } })).row, 4, 'the free row above Total is used');
  assert.equal(w.sheet(ID).shown(5, 2), '23');
  const fixed = world([['Date', 'Sales'], [D('2026-12-31'), 2], ['Grand total', '=SUM(B$2:B$2)']]);
  ok(fixed.ask('fill', { values: { Sales: 10 } }));
  assert.equal(fixed.sheet(ID).shown(4, 2), '12');
});

test('a running number is filled by itself, also when numbers stand there in advance', () => {
  const w = world([['S.No', 'Name', 'City'], [1, 'Ravi', 'Pune']]);
  assert.deepEqual(ok(w.ask('new', { values: { Name: 'Asha' } })).left, ['City']);
  assert.deepEqual(w.sheet(ID).grid()[2], ['2', 'Asha', '']);
  ok(w.ask('undo'));
  assert.equal(w.sheet(ID).grid().length, 2);
  const ready = world([['Sr No', 'Name'], [1, 'Ravi'], [2], [3], [4]]);
  assert.equal(ok(ready.ask('new', { values: { Name: 'Asha' } })).row, 3);
});

test('checkboxes: unticked ones are empty, yes and no are understood', () => {
  const rules = { 'B2:B40': { check: true } }, rows = [['Date', 'Paid', 'Notes'], [D('2026-12-31'), true], ...Array.from({ length: 38 }, () => ['', false])];
  const w = world(rows, { rules });
  const a = ok(w.ask('fill', { values: { Paid: 'yes' } }));
  assert.deepEqual([a.row, a.wrote, a.left], [3, { Paid: 'TRUE' }, ['Notes']]);
  assert.equal(w.sheet(ID).cell(3, 2).v, true);
  err(w.ask('fill', { values: { Paid: false } }), 'conflict');
  assert.deepEqual(err(w.ask('set', { values: { Paid: 'maybe' } }), 'choice').choices, ['yes', 'no']);
  assert.deepEqual(ok(w.ask('set', { values: { Paid: 'no' } })).old, { Paid: 'TRUE' });
  ok(w.ask('undo'));
  assert.equal(w.sheet(ID).cell(3, 2).v, true);
  const fresh = world(rows, { rules });
  ok(fresh.ask('fill', { values: { Paid: true } })); ok(fresh.ask('undo'));
  assert.equal(fresh.sheet(ID).cell(3, 2).v, false, 'the unticked box is back');
  const own = world([['Date', 'Paid'], [D('2027-01-01'), 'N']], { rules: { 'B2:B3': { check: true, boxes: ['Y', 'N'] } } });
  assert.deepEqual(ok(own.ask('fill', { values: { Paid: true } })).wrote, { Paid: 'Y' });
});

test('drop-downs: from a list and from cells, any case; else choice and nothing written', () => {
  const w = world([['Date', 'Status', 'Grade', 'Size'], [D('2026-12-31'), 'Present', 'A+', 7]],
    { rules: { B2: { list: ['Present', 'Absent', 'Half day'] }, C2: { range: () => ['A+', '+ve', 'B', '', 'B'] }, D2: { range: () => [7, 8] } } });
  assert.deepEqual(ok(w.ask('info')).columns.map((c) => c.choices), [undefined, ['Present', 'Absent', 'Half day'], ['A+', '+ve', 'B'], ['7', '8']]);
  const before = snapshot(w);
  assert.deepEqual(err(w.ask('fill', { values: { Grade: 'B', Status: 'late' } }), 'choice'), { ok: false, error: 'choice', column: 'Status', choices: ['Present', 'Absent', 'Half day'] });
  assert.equal(snapshot(w), before);
  assert.deepEqual(ok(w.ask('fill', { values: { Status: 'half  DAY', Grade: '+VE', Size: '8' } })).wrote, { Status: 'Half day', Grade: '+ve', Size: '8' });
  assert.equal(w.sheet(ID).cell(3, 3).f, '');
  assert.equal(w.sheet(ID).cell(3, 4).v, 8);
  assert.ok(w.sheet(ID).cell(3, 2).rule, 'the new row has the drop-down too');
});

test('a choice that looks like a date, a code or a number stays what the list says', () => {
  for (const [choice, held] of [['10-12', '10-12'], ['5/6', '5/6'], ['007', '007'], ['=x', '=x'], ['3', 3], ['2.5', 2.5]]) {
    const w = world([['Date', 'Class']], { rules: { 'B2:B3': { list: ['1-2', choice] } } });
    assert.equal(ok(w.ask('fill', { values: { Class: choice } })).wrote.Class, choice);
    assert.deepEqual([w.sheet(ID).cell(2, 2).v, w.sheet(ID).cell(2, 2).f], [held, '']);
  }
});

test('rules already in the new row are kept', () => {
  const w = world([['Date', 'Status'], [D('2026-12-31'), 'x']], { rules: { 'B3:B9': { list: ['In', 'Out'] } } });
  err(w.ask('fill', { values: { Status: 'x' } }), 'choice');
  ok(w.ask('fill', { values: { Status: 'in' } }));
  assert.deepEqual(w.sheet(ID).cell(3, 2).rule, { list: ['In', 'Out'] });
});

test('a value the sheet itself refuses leaves no half row behind', () => {
  const w = world([['Date', 'Notes', 'Sales'], [D('2026-12-31'), 'a', 1]], { rules: { 'C2:C5': { number: true } } });
  assert.match(err(w.ask('fill', { values: { Notes: 'b', Sales: 'lots' } }), 'google').detail, /C3 violates/);
  assert.equal(w.sheet(ID).grid().length, 2);
  err(w.ask('undo'), 'nothing');
  const s = world([['Date', 'Notes', 'Sales'], [D('2027-01-01'), 'a', 1]], { rules: { 'C2:C5': { number: true } } });
  err(s.ask('set', { values: { Notes: 'b', Sales: 'lots' } }), 'google');
  assert.deepEqual(s.sheet(ID).grid()[1], ['01/01/2027', 'a', '1']);
});

// ---------------------------------------------------------------- texts and numbers

test('texts are never formulas, and keep their zeros, signs and slashes', () => {
  const texts = ['=1+1', '=IMPORTXML("http://x","//a")', '+5', '+91 98765 43210', '-', '-5 rupees', '@home', '+SUM(1)', '0987654321', '007', "'quoted", '5/6', '1-2', '10-12', '3 Jan', 'May 5', 'TRUE', '1e5', '1234567890123456789',
    'sold 5 shirts', '12 kg', 'good day', 'दो 2', '₹ 5/6'];
  for (const s of texts) for (const how of ['new', 'set']) {
    const w = shop(), a = ok(w.ask(how, { values: { Notes: s } })), cell = w.sheet(ID).cell(4, 3);
    assert.deepEqual([cell.v, cell.f, a.wrote.Notes], [s, '', s], `${how} ${s}`);
    assert.equal(cell.fmt, '', 'no format is left behind');
    const e = world([['Notes', 'Other']]);
    ok(e.ask(how, { values: { Notes: s } }));
    assert.deepEqual([e.sheet(ID).cell(2, 1).v, e.sheet(ID).cell(2, 1).f], [s, ''], `${how} ${s} in an empty column`);
  }
});

test('plain text columns take the text as it is', () => {
  for (const atReadsFormulas of [false, true]) {
    const w = world([['Date', 'Phone', 'Notes'], [D('2026-12-31'), { v: '0123', fmt: '@' }, { v: 'x', fmt: '@' }]], {}, { atReadsFormulas });
    ok(w.ask('fill', { values: { Phone: '0987', Notes: '=1+1' } }));
    assert.deepEqual([w.sheet(ID).cell(3, 2).v, w.sheet(ID).cell(3, 3).v, w.sheet(ID).cell(3, 3).f], ['0987', '=1+1', '']);
  }
});

test('numbers stay numbers; typed numbers, times and dates are read where the column holds such', () => {
  const w = world([['Date', 'Sales', 'In time', 'Paid on', 'Notes'], [D('2026-12-31'), 1, { v: 0.375, fmt: 'h:mm' }, D('2026-12-30'), 'x']]);
  const a = ok(w.ask('fill', { values: { Sales: '5,000', 'In time': '9:30 am', 'Paid on': '2 Jan', Notes: '5,000' } }));
  const s = w.sheet(ID);
  assert.deepEqual([s.cell(3, 2).v, s.cell(3, 5).v], [5000, '5,000']);
  assert.deepEqual([a.wrote['In time'], a.wrote['Paid on']], ['9:30', '02/01/2027']);
  ok(w.ask('fill', { values: { Sales: 5000, 'Paid on': '2/1/2027' } }));
  assert.deepEqual(ok(w.ask('set', { values: { Sales: 1234.5 } })).wrote, { Sales: '1234.5' });
  assert.deepEqual(ok(w.ask('set', { values: { Sales: -20 } })).wrote, { Sales: '-20' });
  assert.deepEqual(ok(w.ask('set', { values: { Sales: 0 } })).left, [], 'zero is a value');
  err(w.ask('fill', { values: { Sales: 5 } }), 'conflict');
});

// ---------------------------------------------------------------- the same job twice

test('the same id again gives the first answer and writes nothing, also the next day', () => {
  const w = shop(), job = { id: 'same', values: { Sales: 5 } };
  const first = ok(w.ask('new', job));
  assert.deepEqual(ok(w.ask('new', job)), { ...first, again: true });
  const cache = w.cache; w.cache = {}; // more than six hours later
  assert.deepEqual(ok(w.ask('new', job)), { ...first, again: true });
  assert.equal(w.sheet(ID).grid().length, 4);
  w.cache = cache;
  for (let i = 0; i < 35; i++) ok(w.ask('set', { values: { Sales: i } }));
  assert.equal(ok(w.ask('new', job)).again, true, 'the cache knows it longer than the last 30');
  assert.ok(Object.keys(w.props).length <= 1 + 30 + 20);
});

test('a failed job is not remembered: the same id may try again', () => {
  const w = shop();
  ok(w.ask('fill', { values: { Sales: 5 } }));
  err(w.ask('fill', { id: 'x', values: { Sales: 6 } }), 'conflict');
  assert.deepEqual(ok(w.ask('fill', { id: 'x', values: { Sales: 6 }, replace: true })).wrote, { Sales: '6' });
});

test('very long texts and a full store do not break a finished job', () => {
  const w = shop(), long = 'नमस्ते '.repeat(900);
  assert.equal(ok(w.ask('fill', { id: 'long', values: { Notes: long } })).wrote.Notes, long);
  assert.equal(ok(w.ask('fill', { id: 'long', values: { Notes: long } })).again, true);
  err(w.ask('undo'), 'nothing');
  w.propsFull = true;
  ok(w.ask('fill', { id: 'full', values: { Sales: 5 } }));
  assert.equal(ok(w.ask('fill', { id: 'full', values: { Sales: 5 } })).again, true);
});

// ---------------------------------------------------------------- undo

test('undo clears an added row, once', () => {
  const w = world([['Date', 'Qty', 'Double'], [D('2026-12-31'), 2, '=B2*2']]);
  err(w.ask('undo'), 'nothing');
  ok(w.ask('fill', { values: { Qty: 5 } }));
  const a = ok(w.ask('undo', { id: 'u1' }));
  assert.deepEqual([a.undone, a.added, a.row], [{ Qty: '5' }, true, 3]);
  assert.equal(w.sheet(ID).grid().length, 2);
  assert.equal(ok(w.ask('undo', { id: 'u1' })).again, true);
  err(w.ask('undo'), 'nothing');
});

test('undo puts old content back exactly: numbers, dates, texts that look like numbers, blanks', () => {
  const w = world([['Date', 'Sales', 'Paid on', 'Code', 'Notes'], [D('2027-01-01'), { v: 4000, fmt: '#,##0' }, D('2026-12-30'), '0012', '']]);
  const before = snapshot(w);
  ok(w.ask('set', { values: { Sales: 1, 'Paid on': '5 Jan', Code: '5/6', Notes: '=x' } }));
  assert.notEqual(snapshot(w), before);
  const a = ok(w.ask('undo'));
  assert.deepEqual([a.undone, a.added], [{ Sales: '1', 'Paid on': '05/01/2027', Code: '5/6', Notes: '=x' }, false]);
  assert.equal(snapshot(w), before);
});

test('undo refuses when the cells changed since', () => {
  for (const change of [(s) => { s.cell(4, 2).v = 7; }, (s) => { s.cell(4, 1).v += 1; }, (s) => { s.cell(4, 2).v = ''; }, (s) => s.insertBefore(2), (s) => { s.cell(4, 2).f = '=R[-1]C[0]'; }]) {
    const w = shop();
    ok(w.ask('fill', { values: { Sales: 5 } }));
    change(w.sheet(ID));
    const before = snapshot(w);
    err(w.ask('undo'), 'changed');
    assert.equal(snapshot(w), before);
  }
});

test('undo of a new row keeps the day when someone wrote more in that row', () => {
  const w = shop();
  ok(w.ask('fill', { values: { Sales: 5 } }));
  w.sheet(ID).cell(4, 3).v = 'by hand';
  ok(w.ask('undo'));
  assert.deepEqual(w.sheet(ID).grid()[3], ['01/01/2027', '', 'by hand']);
});

test('undo knows each sheet and its tab; a job that changed nothing has nothing to undo', () => {
  const two = ID.replace('1A', '1B');
  const w = makeWorld({ files: { [ID]: { tabs: [{ name: 'Jan', rows: [['Date', 'Sales']] }, { name: 'Feb', rows: [['Date', 'Sales']] }] }, ...Object.fromEntries([[two, { rows: [['Date', 'Sales']] }]]) } });
  ok(w.ask('fill', { tab: 'Feb', values: { Sales: 1 } }));
  ok(w.ask('fill', { sheet: two, values: { Sales: 2 } }));
  const a = ok(w.ask('undo'));
  assert.deepEqual([a.tab, a.undone], ['Feb', { Sales: '1' }]);
  assert.equal(w.sheet(two).grid().length, 2);
  ok(w.ask('fill', { sheet: two, values: { Sales: 2 } }));
  err(w.ask('undo', { sheet: two }), 'nothing');
});

// ---------------------------------------------------------------- protected, full, big

test('protected cells: said before anything is written', () => {
  const all = shop({ locked: () => true }), before = snapshot(all);
  assert.equal(err(all.ask('fill', { values: { Sales: 1 } }), 'protected').column, 'Sales');
  assert.equal(snapshot(all), before);
  const w = world([['Date', 'Sales', 'Notes', 'Double'], [D('2026-12-31'), 2, 'x', '=B2*2']], { locked: (r, c) => c >= 3 });
  assert.equal(err(w.ask('fill', { values: { Sales: 1, Notes: 'n' } }), 'protected').column, 'Notes');
  assert.equal(ok(w.ask('fill', { values: { Sales: 1 } })).row, 3, 'a protected formula column does not stop the rest');
  assert.deepEqual(w.sheet(ID).grid()[2], ['01/01/2027', '1', '', '']);
  err(world([], { locked: () => true }).ask('columns', { columns: ['A'] }), 'protected');
});

test('a row that cannot be put above Total leaves the Total alone', () => {
  const w = world([['Date', 'Sales', 'X'], [D('2026-12-31'), 2, '=B2'], ['Total', '=SUM(B2:B2)', '=SUM(C2:C2)']]), before = snapshot(w);
  w.sheet(ID).noInsert = true;
  err(w.ask('fill', { values: { Sales: 1 } }), 'protected');
  assert.equal(snapshot(w), before);
});

test('a full grid gets one more row', () => {
  const w = world([['Date', 'Sales'], [D('2026-12-30'), 1], [D('2026-12-31'), 2]], { maxRows: 3 });
  assert.equal(ok(w.ask('fill', { values: { Sales: 3 } })).row, 4);
  assert.equal(w.sheet(ID).maxRows, 4);
  const empty = world([['Date', 'Sales']], { maxRows: 1 });
  ok(empty.ask('info'));
  assert.equal(ok(empty.ask('fill', { values: { Sales: 3 } })).row, 2);
});

test('5,000 rows: few calls to Google, and the right row', () => {
  const rows = [['Date', 'Sales', 'Notes', 'Tax']], start = Date.UTC(2013, 3, 24);
  for (let i = 0; i < 5000; i++) rows.push([D(new Date(start + i * 86400000).toISOString().slice(0, 10)), i, 'x', `=B${i + 2}*2`]);
  const w = world(rows, { maxRows: 6000 });
  ok(w.ask('hello'));
  const began = Date.now(), last = rows[5000][0].d, next = new Date(Date.parse(last) + 86400000).toISOString().slice(0, 10);
  assert.equal(ok(w.ask('fill', { date: next, values: { Sales: 1, Notes: 'n' } })).row, 5002);
  assert.equal(w.sheet(ID).shown(5002, 4), '2');
  const reads = Object.entries(w.calls).filter(([k]) => /^Range\.(get|canEdit)/.test(k)).reduce((n, [, v]) => n + v, 0);
  assert.ok(reads <= 13, `${reads} reads: ${JSON.stringify(w.calls)}`);
  assert.equal(w.calls['SpreadsheetApp.flush'], 1);
  assert.equal(ok(w.ask('read', { which: 'date', date: '2020-02-29' })).values.Date, '29/02/2020');
  ok(w.ask('info', { date: next }));
  assert.ok(Date.now() - began < 8000);
  const filled = world([['Date', 'Qty', 'Twice'], [D('2026-12-31'), 1, '=B2*2'], ...Array.from({ length: 4998 }, (_, i) => ['', '', `=B${i + 3}*2`])], { maxRows: 5000 });
  ok(filled.ask('hello'));
  assert.equal(ok(filled.ask('fill', { values: { Qty: 4 } })).row, 3);
  assert.ok(filled.calls['Range.getFormulasR1C1'] <= 8, 'formulas filled down a long sheet are read in a few big pieces');
});

test('the script stays one file that needs only the spreadsheets permission', () => {
  const s = fs.readFileSync(SCRIPT, 'utf8');
  assert.doesNotMatch(s, /\b(DriveApp|UrlFetchApp|GmailApp|MailApp|Session|ScriptApp|HtmlService|Drive|Sheets)\.\w/);
  assert.match(s, /^\/\*/);
  for (const name of ['allow', 'forgetPhone', 'doGet', 'doPost']) assert.match(s, new RegExp(`^function ${name}\\(`, 'm'));
  assert.doesNotMatch(s, /console\.\w+\([^)]*\bkey\b/);
});

const page = fs.readFileSync(path.join(__dirname, '..', 'sheet.html'), 'utf8');

test('the help page has every step and the parts all site pages have', () => {
  for (const words of ['script.google.com', 'New project', 'New deployment', 'Web app', 'Execute as: Me', 'Who has access: Anyone', 'Authorize access', 'Advanced', '/exec', 'Manage deployments', 'Archive', 'myaccount.google.com/permissions', 'Jarvis setup &gt; Google Sheets']) assert.ok(page.includes(words), words);
  for (const part of [/<meta name="description" content="[^"]{20,}">/, /<meta property="og:title"/, /<link rel="icon"/, /href="site\.css\?v=3"/, /<body><a class="skip" href="#main">/, /<main id="main"/]) assert.match(page, part);
});

test('the help page copies this very script, and shows it when copying fails', async () => {
  const source = /data-script="([^"]+)"/.exec(page)[1];
  assert.equal(path.join(__dirname, '..', source), SCRIPT);
  const script = fs.readFileSync(SCRIPT, 'utf8'), inline = /<script>([\s\S]*?)<\/script>/.exec(page)[1];
  const press = async ({ online = true, clipboard = true, oldCopy = true }) => {
    let click, copied = null, selected = false;
    const parts = { code: { value: '', dataset: { script: source }, focus() {}, select() { selected = true; } }, copy: { addEventListener: (_, f) => { click = f; } }, copied: { textContent: '' } };
    const document = { getElementById: (id) => parts[id], execCommand: () => oldCopy };
    const navigator = { clipboard: { writeText: async (t) => { if (!clipboard) throw new Error('no'); copied = t; } } };
    new Function('document', 'navigator', 'fetch', inline)(document, navigator, async (address) => (online && address === source ? { ok: true, text: async () => script } : { ok: false }));
    await click();
    return { copied, selected, shown: parts.code.value, note: parts.copied.textContent };
  };
  const good = await press({});
  assert.ok(good.copied === script && good.shown === script); assert.match(good.note, /^Copied/);
  const old = await press({ clipboard: false });
  assert.ok(old.selected && old.shown === script); assert.match(old.note, /^Copied/);
  assert.match((await press({ clipboard: false, oldCopy: false })).note, /by hand/);
  const off = await press({ online: false });
  assert.equal(off.copied, null); assert.match(off.note, /could not be loaded/);
});
