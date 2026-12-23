import { spawnSync } from 'node:child_process';
import { cpSync, mkdirSync, mkdtempSync, rmSync, symlinkSync, unlinkSync } from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export const HERE = path.dirname(fileURLToPath(import.meta.url));
export const REPO = path.join(HERE, '../..');
export const OUT = path.join(HERE, '.out');
export const FRONTEND = path.join(REPO, 'frontend');

export function git(...args) {
  const result = spawnSync('git', args, { cwd: REPO, encoding: 'utf8' });
  if (result.status !== 0) throw new Error(result.stderr);
  return result.stdout.trim();
}

/** A copy of the frontend outside the repository: of an old commit, or of the files as they are now. The packages are shared. */
export function withCopy(commit, use) {
  const folder = mkdtempSync(path.join(os.tmpdir(), 'atla-screens-'));
  const copy = path.join(folder, 'frontend');
  const packages = path.join(copy, 'node_modules');
  try {
    if (commit) {
      const tar = path.join(folder, 'old.tar');
      git('archive', '--format=tar', '-o', tar, commit, 'frontend');
      const result = spawnSync('tar', ['-xf', 'old.tar'], { cwd: folder, encoding: 'utf8' });
      if (result.status !== 0) throw new Error(result.stderr);
    } else {
      mkdirSync(copy);
      cpSync(FRONTEND, copy, { recursive: true, filter: (name) => !['node_modules', 'dist'].includes(path.relative(FRONTEND, name).split(path.sep)[0]) });
    }
    symlinkSync(path.join(FRONTEND, 'node_modules'), packages, 'junction');
    return use(copy);
  } finally {
    try { unlinkSync(packages); } catch { /* the link was never made */ } // first the link, so that the real packages stay
    rmSync(folder, { recursive: true, force: true });
  }
}

export function run(env, args = []) {
  const result = spawnSync(process.execPath, [path.join(REPO, 'e2e/node_modules/@playwright/test/cli.js'), 'test', '-c', HERE, ...args], {
    cwd: path.join(REPO, 'e2e'), encoding: 'utf8', env: { ...process.env, ...env, FORCE_COLOR: '0' }, maxBuffer: 1 << 28,
  });
  return { ok: result.status === 0, text: `${result.stdout}${result.stderr}` };
}
