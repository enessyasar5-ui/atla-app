import { expect, test } from '@playwright/test';
import { login, USERS } from './helpers';

/** Yolculuktan sonra "bir daha eşleşmeyelim" ve profilden geri alma. */
test('yolcu sürücüyü engeller ve profilinden geri alır', async ({ page }) => {
  await login(page, USERS.passengerBayrakli);

  // Puanlama kartı yalnızca biten yolculukta çıkar; yolculuk gerçek, yalnızca "bitti" bilgisi taklit
  const rides = page.waitForResponse((response) => new URL(response.url()).pathname === '/api/routes/requests' && response.ok());
  await page.goto('/transport');
  const [ride] = await (await rides).json();
  await page.route('**/api/ratings/pending', (route) =>
    route.fulfill({ json: [{ rideRequestId: ride.id, rateeId: 1, rateeName: 'Deneme', role: 'DRIVER' }] }));
  await page.reload();

  await page.getByRole('button', { name: 'Sorun bildir' }).click();
  await page.getByRole('button', { name: 'Bir daha eşleşmeyelim' }).click();
  await page.getByRole('button', { name: 'Engelle', exact: true }).click();
  await expect(page.getByText(/ile bir daha eşleşmeyeceksin/)).toBeVisible();

  await page.goto('/profile');
  await expect(page.getByText('Engellediğin kişiler')).toBeVisible();
  await page.getByRole('button', { name: 'Engeli kaldır' }).first().click();
  await expect(page.getByText('Engellediğin kişiler')).toBeHidden();
});
