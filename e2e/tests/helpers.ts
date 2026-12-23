import { expect, type Page } from '@playwright/test';

/** Demo verisindeki hesaplar (yalnızca test veritabanında; parola 123456). */
export const USERS = {
  demo: 'demo@ornek-sirket.example',
  driver800: 'driver800@ornek-sirket.example',
  passengerBayrakli: 'yolcu.bayrakli@ornek-sirket.example',
} as const;

export async function login(page: Page, email: string, password = '123456') {
  await page.goto('/auth');
  await page.getByPlaceholder('Email').fill(email);
  await page.getByPlaceholder('Sifre').fill(password);
  await page.getByRole('button', { name: 'Giris yap' }).click();
  await expect(page).toHaveURL(/\/profile$/);
  await acceptUpdatedTermsIfAsked(page);
}

/** Güncel koşullar kabul edilmemişse uygulama bir kez onay ister (özellik: privacy). */
export async function acceptUpdatedTermsIfAsked(page: Page) {
  const accept = page.getByRole('button', { name: 'Okudum, kabul ediyorum' });
  if (await accept.isVisible({ timeout: 3_000 }).catch(() => false)) {
    await accept.click();
    await expect(accept).toBeHidden();
  }
}

/** Ev ve iş kaydı olan bir yolcu. Bu yerler yoksa uygulama yolculuk aramaz, önce onları sorar. */
export async function savePlaces(page: Page) {
  const token = await page.evaluate(() => JSON.parse(localStorage.getItem('social-mobile-store') ?? '{}').state?.token as string);
  const saved = await page.request.patch('/api/me/commute-locations', {
    headers: { Authorization: `Bearer ${token}` },
    data: { homeAddress: 'Ev', homeLatitude: 38.5, homeLongitude: 27.1, workAddress: 'İş', workLatitude: 38.45, workLongitude: 27.2 },
  });
  expect(saved.status()).toBe(200);
}
