#!/usr/bin/env node
'use strict';
// Automatic pull request check, run by .github/workflows/pr-check.yml on every pull request.
// It reads the PR's changes and writes a short review summary (posted as one comment that is updated on each push).
// It fails when:
//  - a changed file still has merge conflict markers,
//  - a file that should never be committed is added (keystore, .env, service account key),
//  - an added file is bigger than MAX_FILE_BYTES.
// It warns (without failing) when app code changes with no test changes, the PR is very large, or the description is empty.
// Locally: node scripts/pr-summary.cjs <base-sha> <head-sha>
const { execFileSync } = require('child_process');

const MAX_FILE_BYTES = 5 * 1024 * 1024;
const LARGE_PR_LINES = 1500;
// A real conflict has both a start (<<<<<<< ) and an end (>>>>>>> ) line; a bare ======= alone is often a Markdown heading underline.
const CONFLICT = { test: (t) => new RegExp('^' + '<'.repeat(7) + ' ', 'm').test(t) && new RegExp('^' + '>'.repeat(7) + ' ', 'm').test(t) };
const NEVER_COMMIT = /(^|\/)(\.env(\.[\w-]+)?|[^/]*\.(jks|keystore|p12|pem)|service-account[^/]*\.json|google-services\.json)$/i;
const ENV_EXAMPLE = /(^|\/)\.env\.(example|sample|template)$/i;

const AREAS = [
  ['Android app', (f) => f.startsWith('android/')],
  ['Backend', (f) => f.startsWith('backend/')],
  ['Web app', (f) => f.startsWith('frontend/')],
  ['Desktop agent', (f) => f.startsWith('desktop-agent/')],
  ['Voice training', (f) => f.startsWith('voice-training/')],
  ['Copied voice', (f) => f.startsWith('voice-copy/')],
  ['Tests', (f) => f.startsWith('tests/') || /\/src\/test\//.test(f) || /(^|\/)tests?\//.test(f)],
  ['CI workflows', (f) => f.startsWith('.github/')],
  ['Scripts', (f) => f.startsWith('scripts/')],
  ['Website', (f) => !f.includes('/') && /\.(html|css|js)$/.test(f)],
  ['Docs', (f) => /\.md$/i.test(f)],
];
// App code whose changes should normally come with a test change.
const NEEDS_TESTS = [
  ['android/app/src/main/', (f) => f.includes('/src/test/')],
  ['backend/', (f) => f.startsWith('tests/')],
  ['desktop-agent/', (f) => f.startsWith('desktop-agent/') && /(^|\/)tests?\/|test_[^/]*\.py$/.test(f)],
];

/** Areas touched by the changed paths, in AREAS order. */
function areasOf(paths) {
  return AREAS.filter(([, match]) => paths.some(match)).map(([name]) => name);
}

/**
 * Builds the review from the changed files.
 * files: [{ path, status ('A' added, 'M', 'D', 'R'), added, removed, bytes (size at head, or null), text (head text, or null) }]
 * Returns { ok, failures, warnings, markdown }.
 */
function review(files, body) {
  const failures = [];
  const warnings = [];
  const live = files.filter((f) => f.status !== 'D');
  for (const f of live) {
    if (f.text != null && CONFLICT.test(f.text)) failures.push(`\`${f.path}\` still has merge conflict markers.`);
    if (f.status === 'A' && NEVER_COMMIT.test(f.path) && !ENV_EXAMPLE.test(f.path)) {
      failures.push(`\`${f.path}\` looks like a secret or signing file. Remove it and use a GitHub secret instead.`);
    }
    if (f.status === 'A' && f.bytes != null && f.bytes > MAX_FILE_BYTES) {
      failures.push(`\`${f.path}\` is ${(f.bytes / 1048576).toFixed(1)} MB. Keep big files out of git (download them in CI or use a release).`);
    }
  }
  const paths = files.map((f) => f.path);
  for (const [prefix, isTest] of NEEDS_TESTS) {
    const changed = paths.some((p) => p.startsWith(prefix) && !isTest(p));
    if (changed && !paths.some(isTest)) warnings.push(`\`${prefix}\` changed but no tests for it changed.`);
  }
  const added = files.reduce((n, f) => n + (f.added || 0), 0);
  const removed = files.reduce((n, f) => n + (f.removed || 0), 0);
  if (added + removed > LARGE_PR_LINES) warnings.push(`Large PR (${added + removed} lines changed). Consider splitting it so it is easier to review.`);
  if (!String(body || '').trim()) warnings.push('The PR description is empty. Say what changed and how it was tested.');

  const areas = areasOf(paths);
  const lines = [
    '<!-- jarvis-pr-check -->',
    `### ${failures.length ? '❌' : '✅'} Automatic PR check`,
    '',
    `**${files.length}** file(s) changed, **+${added} / -${removed}** lines. Areas: ${areas.length ? areas.join(', ') : 'none'}.`,
    '',
  ];
  if (failures.length) lines.push('**Must fix**', ...failures.map((m) => `- ${m}`), '');
  if (warnings.length) lines.push('**Worth a look**', ...warnings.map((m) => `- ${m}`), '');
  if (!failures.length && !warnings.length) lines.push('No problems found.', '');
  lines.push('Other checks on this PR: Quality gate and Backend and desktop tests run on every PR; Android unit tests and the APK build run when `android/` changes.');
  return { ok: failures.length === 0, failures, warnings, markdown: lines.join('\n') + '\n' };
}

function git(args) {
  return execFileSync('git', args, { encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
}

/** Reads the changed files between two commits from git. */
function changedFiles(base, head) {
  const numstat = new Map();
  for (const line of git(['diff', '--numstat', '-z', '--no-renames', `${base}...${head}`]).split('\0')) {
    const m = /^(-|\d+)\t(-|\d+)\t(.+)$/.exec(line.replace(/^\n/, ''));
    if (m) numstat.set(m[3], { added: m[1] === '-' ? 0 : +m[1], removed: m[2] === '-' ? 0 : +m[2], binary: m[1] === '-' });
  }
  const parts = git(['diff', '--name-status', '-z', '--no-renames', `${base}...${head}`]).split('\0').filter(Boolean);
  const files = [];
  for (let i = 0; i + 1 < parts.length; i += 2) {
    const status = parts[i][0];
    const path = parts[i + 1];
    let bytes = null;
    let text = null;
    if (status !== 'D') {
      bytes = Number(git(['cat-file', '-s', `${head}:${path}`]).trim());
      if (!(numstat.get(path) || {}).binary && bytes <= MAX_FILE_BYTES) text = git(['show', `${head}:${path}`]);
    }
    const { added = 0, removed = 0 } = numstat.get(path) || {};
    files.push({ path, status, added, removed, bytes, text });
  }
  return files;
}

if (require.main === module) {
  const [base, head] = process.argv.slice(2);
  if (!base || !head) {
    console.error('Usage: node scripts/pr-summary.cjs <base-sha> <head-sha>');
    process.exit(2);
  }
  const result = review(changedFiles(base, head), process.env.PR_BODY);
  process.stdout.write(result.markdown);
  for (const f of result.failures) console.error(`::error::${f.replace(/`/g, '')}`);
  for (const w of result.warnings) console.error(`::warning::${w.replace(/`/g, '')}`);
  process.exit(result.ok ? 0 : 1);
}

module.exports = { review, areasOf, MAX_FILE_BYTES, LARGE_PR_LINES };
