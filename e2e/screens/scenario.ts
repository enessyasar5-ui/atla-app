import { expect } from '@playwright/test';
import type { Answers, Drawn, Frame, Look, Point, Stage, StageOptions } from './stage';

/**
 * A scenario is data: what the server answers, what the person does, what must be true.
 * It names only things a person or the server can see, so it stays the same when the code behind the screen is written again.
 */
export type Step =
  // what a person does
  | { tap: string; nth?: number }
  | { go: string }
  | { type: string; into: string }
  | { check: string }
  | { tapMap: Drawn | Point }
  | { dragMap: Drawn; to: Point }
  | { reload: true }
  // what the world does
  | { answer: Answers }
  | { gps: Point }
  | { push: string; body: unknown }
  | { wait: number }
  | { release: true }
  | { drop: true }
  // what must be true now
  | { see: string | string[] }
  /** Like `see`, but it is really on the screen and nothing lies over it. */
  | { readable: string }
  | { hidden: string | string[] }
  | { rests: true }
  | { disabled: string }
  | { enabled: string }
  // what must have happened since the last action
  | { sent: string; body?: unknown; times?: number }
  | { notSent: string }
  | { did: Record<string, unknown> }
  | { live: Partial<Frame>; times?: number }
  | { mapDid: Drawn }
  // what is on the map now
  | { drawn: Drawn; times?: number }
  | { notDrawn: Drawn };

export type Scenario = {
  id: string;
  name: string;
  path?: string;
  steps: Step[];
} & StageOptions;

const list = (value: string | string[]) => (Array.isArray(value) ? value : [value]);

/** Is every field of `part` in `whole`? A pattern matches a text. */
export function has(whole: unknown, part: unknown): boolean {
  if (part instanceof RegExp) return typeof whole === 'string' && part.test(whole);
  if (part === null || typeof part !== 'object') return Object.is(whole, part);
  if (whole === null || typeof whole !== 'object') return false;
  if (Array.isArray(part)) return Array.isArray(whole) && whole.length === part.length && part.every((item, i) => has(whole[i], item));
  return Object.entries(part).every(([key, value]) => has((whole as Record<string, unknown>)[key], value));
}

const ACTIONS = ['tap', 'go', 'type', 'check', 'tapMap', 'dragMap', 'reload', 'gps', 'push', 'wait', 'release', 'drop'];

export async function play(stage: Stage, scenario: Scenario, record: (name: string, look: Look) => Promise<void>) {
  const { page } = stage;
  await stage.set();
  await stage.enter(scenario.path);
  let look = await stage.look();
  await record('open', look);

  for (const [index, step] of scenario.steps.entries()) {
    const where = `${scenario.id} step ${index + 1} ${JSON.stringify(step, (_key, value) => (value instanceof RegExp ? String(value) : value))}`;
    const count = (found: number, times: number | undefined, all: unknown) => {
      const ok = times === undefined ? found > 0 : found === times;
      expect(ok, `${where}\nfound ${found} in ${JSON.stringify(all, null, 1).slice(0, 6000)}`).toBe(true);
    };

    if ('answer' in step) stage.answer(step.answer);
    else if ('tap' in step) {
      const exact = page.getByRole('button', { name: step.tap, exact: true });
      const button = await exact.count() > 0 ? exact : page.getByRole('button', { name: step.tap });
      await button.nth(step.nth ?? 0).click({ timeout: 5000 });
    }
    else if ('go' in step) await page.getByRole('link', { name: step.go }).click({ timeout: 5000 });
    else if ('type' in step) await page.getByPlaceholder(step.into).fill(step.type);
    else if ('check' in step) await page.getByLabel(step.check).click({ timeout: 5000 });
    else if ('tapMap' in step || 'dragMap' in step) {
      const isPoint = 'tapMap' in step && Array.isArray(step.tapMap);
      const hit = await page.evaluate(([event, wanted, point]) => (
        (window as unknown as { __map: { fire(...args: unknown[]): boolean } }).__map.fire(event, wanted, point)
      ), 'dragMap' in step
        ? ['dragend', step.dragMap, step.to] as const
        : ['click', isPoint ? null : step.tapMap, isPoint ? step.tapMap : null] as const);
      expect(hit, `${where}\nnothing on the map to touch`).toBe(true);
    } else if ('reload' in step) await page.reload();
    else if ('gps' in step) await page.evaluate((point) => (window as unknown as { __gps(p: unknown): number }).__gps(point), step.gps);
    else if ('drop' in step) await stage.drop();
    else if ('release' in step) await stage.release();
    else if ('rests' in step) expect(await stage.work(), `${where}\nthe screen draws itself again and again`).toBeLessThan(50);
    else if ('push' in step) stage.push(step.push, step.body);
    else if ('see' in step) for (const text of list(step.see)) await expect(page.getByText(text).first(), where).toBeVisible({ timeout: 2000 });
    else if ('readable' in step) {
      const text = page.getByText(step.readable).first();
      await expect(text, where).toBeVisible({ timeout: 2000 });
      await expect.poll(() => text.evaluate((element) => {
        const { x, y, width, height } = element.getBoundingClientRect();
        return element.contains(document.elementFromPoint(x + width / 2, y + height / 2));
      }), { message: `${where}\nsomething lies over it, or it is outside the screen`, timeout: 2000 }).toBe(true);
    } else if ('hidden' in step) for (const text of list(step.hidden)) await expect(page.getByText(text), where).toHaveCount(0, { timeout: 500 });
    else if ('disabled' in step) await expect(page.getByRole('button', { name: step.disabled }).first(), where).toBeDisabled({ timeout: 500 });
    else if ('enabled' in step) await expect(page.getByRole('button', { name: step.enabled }).first(), where).toBeEnabled({ timeout: 500 });
    else if ('sent' in step) {
      const wanted = 'body' in step ? { call: step.sent, body: step.body } : { call: step.sent };
      count(look.requests.filter((request) => has(request, wanted)).length, step.times, look.requests);
    } else if ('notSent' in step) count(look.requests.filter((request) => request.call.startsWith(step.notSent)).length, 0, look.requests);
    else if ('did' in step) count(look.did.filter((item) => has(item, step.did)).length, undefined, look.did);
    else if ('live' in step) count(look.frames.filter((item) => has(item, step.live)).length, step.times, look.frames);
    else if ('mapDid' in step) count(look.mapLog.filter((item) => has(item, step.mapDid)).length, undefined, look.mapLog);
    else if ('drawn' in step) count(look.map.filter((item) => has(item, step.drawn)).length, step.times, look.map);
    else if ('notDrawn' in step) count(look.map.filter((item) => has(item, step.notDrawn)).length, 0, look.map);

    if (Object.keys(step).some((key) => ACTIONS.includes(key))) {
      await stage.settle('wait' in step ? step.wait : undefined);
      look = await stage.look();
      await record(`${index + 1}-${Object.keys(step)[0]}`, look);
    }
  }

  expect(stage.unanswered, `${scenario.id}: the app asked for something the scenario has no answer for`).toEqual([]);
  expect(stage.crashes, `${scenario.id}: the app crashed`).toEqual([]);
}
