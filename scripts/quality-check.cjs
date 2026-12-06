#!/usr/bin/env node
'use strict';
// Repository quality gate, run by CI on every push and pull request (and locally: node scripts/quality-check.cjs).
// It fails when:
//  - a source file grows past MAX_LINES (two older files have a fixed ceiling until they are split; they may shrink, never grow),
//  - a catch block is completely empty (log the error, or write a comment that says why it is safe to ignore),
//  - something that looks like a real API key or token is committed,
//  - a backend response allows every origin (CORS "*"),
//  - an Android error log is labelled with a keyword ("Class.try") instead of the method it came from.
const fs = require('fs');
const path = require('path');

const ROOT = path.resolve(__dirname, '..');
const MAX_LINES = 1000;
// Older files still over the limit. The number is the most lines each may have; lower it when a file shrinks.
const CEILINGS = {
  'android/app/src/main/java/com/growthos/jarvis/WakeWordService.java': 1400,
  'frontend/script.js': 1160
};
const SOURCE_DIRS = ['android/app/src', 'backend', 'frontend', 'desktop-agent', 'tests', 'scripts'];
const ROOT_FILES = ['site.js', 'launch-config.js'];
const SOURCE_EXT = new Set(['.java', '.kt', '.js', '.cjs', '.mjs', '.py']);
const SKIP_DIRS = new Set(['node_modules', 'build', '.gradle', '__pycache__', '.pytest_cache']);

const EMPTY_CATCH = /catch\s*(\([^)]*\))?\s*\{\s*\}/g;
const EMPTY_EXCEPT = /except[^:\n]*:\s*pass\b/g;
const SECRET = /AIza[0-9A-Za-z_-]{35}|\bsk-[A-Za-z0-9]{32,}|\bghp_[A-Za-z0-9]{36}|\bxox[baprs]-[A-Za-z0-9-]{10,}|-----BEGIN (?:RSA |EC )?PRIVATE KEY-----/g;
const BAD_LOG_LABEL = /ErrorLog\.ignored\("\w+\.(?:try|catch|if|for|while|switch|synchronized|new|return|lambda)"/g;
const CORS_ANY = /Access-Control-Allow-Origin['"]?\s*[:,]\s*['"]\*['"]/gi;

function lineOf(text, index) { return text.slice(0, index).split('\n').length; }

/** Problems in one file's text. rel is the path from the repository root, with forward slashes. */
function checkText(rel, text) {
  const problems = [];
  const ext = path.extname(rel);
  const lines = text.split('\n').length - (text.endsWith('\n') ? 1 : 0);
  const limit = CEILINGS[rel] || MAX_LINES;
  if (lines > limit) {
    problems.push(`${rel}: ${lines} lines, the limit is ${limit}. Split it into smaller classes or modules.`);
  }
  const isTestOrGate = rel.startsWith('tests/') || rel.startsWith('scripts/') || /[\\/]test[\\/]/.test(rel);
  const patterns = [[EMPTY_CATCH, 'empty catch block: log the error or say in a comment why it is safe to ignore']];
  if (ext === '.java') patterns.push([BAD_LOG_LABEL, 'error log label names a keyword: use "Class.method"']);
  if (ext === '.py') patterns.push([EMPTY_EXCEPT, '"except: pass": log the error or say in a comment why it is safe to ignore']);
  if (!isTestOrGate) {
    patterns.push([SECRET, 'looks like a real API key or token: move it to an environment variable or secret']);
    if (rel.startsWith('backend/')) patterns.push([CORS_ANY, 'CORS allows every origin: use the allow-list in server.js']);
  }
  for (const [re, why] of patterns) {
    re.lastIndex = 0;
    let m;
    while ((m = re.exec(text))) problems.push(`${rel}:${lineOf(text, m.index)}: ${why}`);
  }
  return problems;
}

function walk(dir, out) {
  let entries;
  try { entries = fs.readdirSync(dir, { withFileTypes: true }); } catch (e) {
    if (e.code === 'ENOENT') return out; // An optional folder that is not in this checkout.
    throw e;
  }
  for (const e of entries) {
    if (e.isDirectory()) { if (!SKIP_DIRS.has(e.name)) walk(path.join(dir, e.name), out); }
    else if (SOURCE_EXT.has(path.extname(e.name))) out.push(path.join(dir, e.name));
  }
  return out;
}

function checkRepo(root = ROOT) {
  const files = [];
  for (const d of SOURCE_DIRS) walk(path.join(root, d), files);
  for (const f of ROOT_FILES) if (fs.existsSync(path.join(root, f))) files.push(path.join(root, f));
  const problems = [];
  for (const f of files) {
    const rel = path.relative(root, f).split(path.sep).join('/');
    problems.push(...checkText(rel, fs.readFileSync(f, 'utf8')));
  }
  return { files: files.length, problems };
}

if (require.main === module) {
  const { files, problems } = checkRepo();
  if (problems.length) {
    for (const p of problems) console.error(`::error::${p}`);
    console.error(`Quality check failed: ${problems.length} problem(s) in ${files} files.`);
    process.exit(1);
  }
  console.log(`Quality check passed: ${files} files.`);
}

module.exports = { checkText, checkRepo, MAX_LINES, CEILINGS };
