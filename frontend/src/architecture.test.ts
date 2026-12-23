import { describe, expect, it } from 'vitest';

/** The borders between the features. ModuleBoundaryTest and ModulePagesTest do the same for the server. */
const code = import.meta.glob<string>(['./**/*.{ts,tsx}', '!./**/*.test.ts'], { query: '?raw', import: 'default', eager: true });
const pages = import.meta.glob<string>('./features/*/README.md', { query: '?raw', import: 'default', eager: true });
const scenarios = Object.values(import.meta.glob<string>('../../e2e/screens/*.scenarios.ts', { query: '?raw', import: 'default', eager: true })).join('\n');

const files = Object.fromEntries(Object.entries(code).map(([name, text]) => [name.slice(2), text]));
const featureOf = (file: string) => file.match(/^features\/([^/]+)/)?.[1];
const hasDoor = (feature: string) => `features/${feature}/index.ts` in files;

function resolve(from: string, target: string) {
  const parts = from.split('/').slice(0, -1);
  for (const part of target.split('/')) {
    if (part === '..') parts.pop();
    else if (part !== '.') parts.push(part);
  }
  return parts.join('/');
}
const imports = Object.entries(files).flatMap(([from, text]) => (
  [...text.matchAll(/(?:from|import)\s*\(?\s*'(\.[^']*)'/g)].map(([, target]) => ({ from, to: resolve(from, target) }))
));

/** They have one or two files and no door yet. This list can only get shorter. */
const WITHOUT_DOOR = ['admin', 'boarding-pin', 'company-invite', 'event-rides', 'notices', 'own-stop', 'privacy', 'push', 'referral',
  'reservation-cancel', 'stop-hazards', 'trip-rating', 'trip-safety', 'user-block'];

describe('borders', () => {
  it('sees the code', () => {
    expect(imports.length).toBeGreaterThan(200);
  });

  it('every new feature has a door', () => {
    const features = [...new Set(Object.keys(files).map(featureOf).filter((name) => name !== undefined))];
    expect(features.filter((name) => !hasDoor(name)).sort()).toEqual(WITHOUT_DOOR);
  });

  it('nobody goes around a door', () => {
    const wrong = imports.filter(({ from, to }) => {
      const feature = featureOf(to);
      return feature && feature !== featureOf(from) && hasDoor(feature) && to !== `features/${feature}`;
    });
    expect(wrong).toEqual([]);
  });

  it('the lower parts do not know the upper ones', () => {
    const above: Record<string, RegExp> = { lib: /^(features|pages|components)\//, types: /^(features|pages|components|lib|store)\//, store: /^(features|pages|components)\//, features: /^pages\//, components: /^pages\// };
    expect(imports.filter(({ from, to }) => above[from.split('/')[0]]?.test(to))).toEqual([]);
  });

  it('features do not go in a circle', () => {
    const next = new Map<string, Set<string>>();
    for (const { from, to } of imports) {
      const [a, b] = [featureOf(from), featureOf(to)];
      if (a && b && a !== b) next.set(a, (next.get(a) ?? new Set()).add(b));
    }
    const circles: string[] = [];
    const walk = (feature: string, way: string[]) => {
      if (way.includes(feature)) circles.push([...way.slice(way.indexOf(feature)), feature].join(' -> '));
      else next.get(feature)?.forEach((other) => walk(other, [...way, feature]));
    };
    [...next.keys()].forEach((feature) => walk(feature, []));
    expect(circles).toEqual([]);
  });

  it('only the map knows Google Maps', () => {
    const wrong = Object.keys(files).filter((file) => featureOf(file) !== 'map' && /\bgoogle\??\.maps\b|\bwindow\.google\b/.test(files[file]));
    expect(wrong).toEqual([]);
  });

  it('no file is too long to write again in one go', () => {
    const allowed = ['pages/event-detail-page.tsx', 'types/api.ts']; // can only get shorter
    const long = Object.keys(files).filter((file) => files[file].split('\n').length > 400);
    expect(long.sort()).toEqual(allowed);
  });
});

describe('the pages for the next writer', () => {
  const PARTS = ['**Purpose.**', '## How it should work', '## Contract', '## Must stay true', '## Delete and rewrite when', "## Don't delete when", '## Known gaps'];
  const withDoor = [...new Set(Object.keys(files).map(featureOf))].filter((name) => name !== undefined).filter(hasDoor);

  it.each(withDoor)('%s has a page, and the page tells the truth', (feature) => {
    const page = pages[`./features/${feature}/README.md`] ?? '';
    const places = PARTS.map((part) => page.indexOf(part));
    expect(places, `the parts of the page: ${PARTS.join(', ')}`).toEqual([...places].sort((a, b) => a - b));
    expect(places).not.toContain(-1);

    const listed = [...(page.match(/- \*\*Needs:\*\*(.*)/)?.[1] ?? '').matchAll(/`([^`]+)`/g)].map(([, name]) => name).sort();
    const used = imports.filter(({ from, to }) => featureOf(from) === feature && featureOf(to) !== feature && !to.startsWith('types/'))
      .map(({ to }) => featureOf(to) ?? to);
    expect(listed, 'Needs').toEqual([...new Set(used)].sort());

    const door = files[`features/${feature}/index.ts`];
    const names = [...(page.match(/- \*\*Door:\*\*(.*)/)?.[1] ?? '').matchAll(/`([A-Za-z]+)`/g)].map(([, name]) => name);
    expect(names.filter((name) => !door.includes(name)), 'names that are not in index.ts').toEqual([]);

    const proofs = [...(page.split('## Must stay true')[1] ?? '').split('## Delete')[0].matchAll(/`(\d\d[a-z]?)`/g)].map(([, id]) => id);
    expect(proofs.filter((id) => !scenarios.includes(`id: '${id}'`)), 'scenarios that do not exist').toEqual([]);
  });
});
