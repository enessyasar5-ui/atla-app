import { mkdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { test } from '@playwright/test';
import { DRIVER } from './driver.scenarios';
import { PAGES } from './pages.scenarios';
import { PASSENGER } from './passenger.scenarios';
import { SHARED } from './shared.scenarios';
import { play } from './scenario';
import { Stage, type Look } from './stage';

/** SCREENS_RECORD=<folder>: also write down every step, so compare.mjs can put two versions of the app side by side. */
const folder = process.env.SCREENS_RECORD;

for (const scenario of [...PASSENGER, ...DRIVER, ...SHARED, ...PAGES]) {
  test(`${scenario.id} ${scenario.name}`, async ({ page }) => {
    const looks: { step: string; look: Look }[] = [];
    const target = folder && path.join(folder, scenario.id);
    if (target) mkdirSync(target, { recursive: true });
    try {
      await play(new Stage(page, scenario), scenario, async (step, look) => {
        if (!target) return;
        looks.push({ step, look });
        await page.mouse.move(0, 0); // no button may look different because the mouse is still on it
        await page.screenshot({ path: path.join(target, `${step}.png`), animations: 'disabled', caret: 'hide' });
      });
    } finally {
      if (target) writeFileSync(path.join(target, 'steps.json'), JSON.stringify(looks, null, 1));
    }
  });
}
