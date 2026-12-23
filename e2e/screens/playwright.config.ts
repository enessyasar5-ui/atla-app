import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { defineConfig, devices } from '@playwright/test';

/** The ride screen with a fake server and a fake map. Needs no backend and no database. See README.md in this folder. */
const here = path.dirname(fileURLToPath(import.meta.url));
const port = process.env.SCREENS_PORT ?? '5199';
const frontend = process.env.SCREENS_FRONTEND ?? path.join(here, '../../frontend');
const out = process.env.SCREENS_APP ?? path.join(here, '.out/app');
const vite = `node "${path.join(frontend, 'node_modules/vite/bin/vite.js')}"`;

export default defineConfig({
  testDir: here,
  outputDir: path.join(here, '.out/results'),
  timeout: 90_000,
  workers: Number(process.env.SCREENS_WORKERS ?? 2),
  fullyParallel: true,
  retries: 0, // the clock and the server are fake: a scenario that fails sometimes is a mistake, not bad luck
  forbidOnly: Boolean(process.env.CI),
  reporter: process.env.CI ? [['list'], ['html', { open: 'never', outputFolder: path.join(here, '.out/report') }]] : [['list']],
  use: {
    ...devices['Desktop Chrome'],
    channel: process.env.E2E_CHANNEL ?? 'chrome',
    baseURL: `http://127.0.0.1:${port}`,
    locale: 'tr-TR',
    timezoneId: 'Europe/Istanbul',
    viewport: { width: 430, height: 900 },
    screenshot: 'only-on-failure',
    serviceWorkers: 'block',
  },
  webServer: {
    // the built app, the same as people get
    command: `${vite} build --outDir "${out}" --emptyOutDir --logLevel error && ${vite} preview --outDir "${out}" --host 127.0.0.1 --port ${port} --strictPort`,
    cwd: frontend,
    url: `http://127.0.0.1:${port}`,
    timeout: 120_000,
    reuseExistingServer: false,
    env: { VITE_GOOGLE_MAPS_API_KEY: 'test-only', VITE_API_BASE_URL: `http://127.0.0.1:${port}` },
  },
});
