import { defineConfig, devices } from '@playwright/test';

/**
 * Atla! uçtan uca testleri (docs/testing.md).
 * Playwright test backend'ini (8091, social_db_e2e) ve ön yüzü (5174) kendisi açar, testler bitince kapatır.
 * Senin geliştirme ortamınla (8080/5173) çakışmaz.
 */
const FRONTEND_PORT = process.env.E2E_FRONTEND_PORT ?? '5174';
const BACKEND_PORT = process.env.E2E_BACKEND_PORT ?? '8091';

export default defineConfig({
  testDir: './tests',
  timeout: 60_000,
  expect: { timeout: 15_000 },
  fullyParallel: false, // testler aynı demo verisini paylaşır; sırayla çalışsın
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [['list'], ['html', { open: 'never' }]] : [['list'], ['html', { open: 'on-failure' }]],
  use: {
    baseURL: `http://localhost:${FRONTEND_PORT}`,
    locale: 'tr-TR',
    timezoneId: 'Europe/Istanbul',
    viewport: { width: 430, height: 900 }, // telefon boyutu
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    video: 'retain-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'], channel: process.env.E2E_CHANNEL, viewport: { width: 430, height: 900 } } }],
  webServer: [
    {
      command: 'node start-backend.mjs',
      stdout: 'pipe', // backend açılmazsa nedeni test çıktısında görünsün
      url: `http://localhost:${BACKEND_PORT}/api/features`,
      timeout: 180_000,
      reuseExistingServer: !process.env.CI,
      env: { E2E_BACKEND_PORT: BACKEND_PORT, E2E_FRONTEND_PORT: FRONTEND_PORT },
    },
    {
      command: 'npm --prefix ../frontend run dev -- --strictPort',
      url: `http://localhost:${FRONTEND_PORT}`,
      timeout: 120_000,
      reuseExistingServer: !process.env.CI,
      env: {
        E2E_BACKEND_URL: `http://localhost:${BACKEND_PORT}`,
        E2E_FRONTEND_PORT: FRONTEND_PORT,
        VITE_GOOGLE_MAPS_API_KEY: '', // harita yerel yedek görünümde; Google'a istek gitmez
      },
    },
  ],
});
