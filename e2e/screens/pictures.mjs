// Makes the pictures of the README from the scenarios, so they never show an old screen.   node screens/pictures.mjs
import { copyFileSync, mkdirSync, readdirSync, rmSync } from 'node:fs';
import path from 'node:path';
import { OUT, REPO, run } from './versions.mjs';

const PICTURES = { 'find-a-driver': ['03a', '2-tap'], 'accepted-ride': ['07a', '6-wait'], 'driver-chooses-a-road': ['11', '1-tap'] };
const from = path.join(OUT, 'pictures');
const to = path.join(REPO, 'docs/images');
rmSync(from, { recursive: true, force: true });
const { ok, text } = run({ SCREENS_RECORD: from }, ['-g', ` (${Object.values(PICTURES).map(([scenario]) => scenario).join('|')}) `]);
if (!ok) throw new Error(text);
mkdirSync(to, { recursive: true });
for (const [name, [scenario, step]] of Object.entries(PICTURES)) copyFileSync(path.join(from, scenario, `${step}.png`), path.join(to, `${name}.png`));
console.log(readdirSync(to).join(', '));
