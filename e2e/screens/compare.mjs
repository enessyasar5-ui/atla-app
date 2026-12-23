// Is the screen still the same? Plays every scenario on an old version and on the files as they are now, and compares every step:
// the page, the requests, the live messages, the map and a picture.   node screens/compare.mjs <old commit or tag> [scenario ids]
import { createHash } from 'node:crypto';
import { existsSync, readdirSync, readFileSync, renameSync, rmSync } from 'node:fs';
import path from 'node:path';
import { git, HERE, OUT, run, withCopy } from './versions.mjs';

const [ref, only] = process.argv.slice(2);
if (!ref) throw new Error('Which old version? For example: node screens/compare.mjs origin/main');
const commit = git('rev-parse', `${ref}^{commit}`);
const scenarios = createHash('sha256');
for (const name of readdirSync(HERE).filter((item) => /\.(ts|js)$/.test(item)).sort()) scenarios.update(readFileSync(path.join(HERE, name)));
const oldFolder = path.join(OUT, 'record', `${commit.slice(0, 10)}-${scenarios.digest('hex').slice(0, 10)}`);
const newFolder = path.join(OUT, 'record', 'new');
const grep = only ? ['-g', ` (${only}) `] : [];

const finish = (name, result) => {
  console.log(`${name}: ${result.text.match(/\d+ (passed|failed)[^\n]*/g)?.join(', ') ?? result.text.slice(-2000)}`);
  if (!result.ok) console.log(result.text.split('\n').filter((line) => /✘|Error:/.test(line)).slice(0, 20).join('\n'));
  return result.ok;
};
let ok = true;
if (!existsSync(oldFolder)) {
  const half = `${oldFolder}-half`;
  rmSync(half, { recursive: true, force: true });
  ok = finish(`old ${ref}`, withCopy(commit, (copy) => run({ SCREENS_FRONTEND: copy, SCREENS_RECORD: half, SCREENS_APP: path.join(OUT, 'app-old') })));
  if (ok) renameSync(half, oldFolder);
}
rmSync(newFolder, { recursive: true, force: true });
ok = finish('new', run({ SCREENS_RECORD: newFolder }, grep)) && ok;

const from = existsSync(oldFolder) ? oldFolder : `${oldFolder}-half`;
const differences = [];
let steps = 0;
let pictures = 0;
const short = (value) => JSON.stringify(value)?.slice(0, 260);
function firstDifference(a, b, where) {
  if (Object.is(a, b)) return null;
  if (typeof a === 'string' && typeof b === 'string') {
    let i = 0;
    while (a[i] === b[i]) i += 1;
    return `${where}: "${a.slice(Math.max(0, i - 60), i + 80)}" | "${b.slice(Math.max(0, i - 60), i + 80)}"`;
  }
  if (a && b && typeof a === 'object' && typeof b === 'object') {
    for (const key of new Set([...Object.keys(a), ...Object.keys(b)])) {
      const found = firstDifference(a[key], b[key], `${where}.${key}`);
      if (found) return found;
    }
    return null;
  }
  return `${where}: ${short(a)} | ${short(b)}`;
}
for (const id of only ? only.split('|') : [...new Set([...readdirSync(from), ...readdirSync(newFolder)])].sort()) {
  const read = (folder) => (existsSync(path.join(folder, id, 'steps.json')) ? JSON.parse(readFileSync(path.join(folder, id, 'steps.json'), 'utf8')) : []);
  const [before, after] = [read(from), read(newFolder)];
  if (before.length !== after.length || before.length === 0) differences.push(`${id}: ${before.length} steps | ${after.length} steps`);
  for (const [i, { step, look }] of before.entries()) {
    if (!after[i]) break;
    steps += 1;
    for (const part of Object.keys(look)) {
      const found = firstDifference(look[part], after[i].look[part], `${id} ${step} ${part}`);
      if (found) differences.push(found);
    }
    const [a, b] = [from, newFolder].map((folder) => readFileSync(path.join(folder, id, `${step}.png`)));
    pictures += 1;
    if (!a.equals(b)) differences.push(`${id} ${step} picture`);
  }
}
console.log(`${steps} steps and ${pictures} pictures compared, ${differences.length} different`);
differences.slice(0, 40).forEach((line) => console.log(`  ${line}`));
process.exitCode = ok && differences.length === 0 && steps > 0 ? 0 : 1;
