import { expect, test } from '@playwright/test';
import { login, savePlaces } from './helpers';

/**
 * Yolcu kendi biniş noktasını seçer. Haritada nokta aramak yerine eşleşme ve denetim yanıtları sabitlenir;
 * kuralların kendisi OwnStopIT'te gerçek sunucuyla sınanır. İtiraz gerçek sunucuya gider.
 */
const MATCH = {
  routeOfferId: 999001, activeTripId: 1, driverId: 1, driverName: 'Deneme Surucu', context: 'INDIVIDUAL',
  routeOriginStopId: 1, routeOriginStopName: 'Menemen Gar', routeOriginLatitude: 38.6076, routeOriginLongitude: 27.0703,
  routeDestinationStopId: 2, routeDestinationStopName: 'Turkcell Merkez', routeDestinationLatitude: 38.449, routeDestinationLongitude: 27.2048,
  availableSeats: 3, reservedSeats: 0, remainingSeats: 3, requestedSeats: 1, requestable: true, rejectionReason: null, matchQuality: 'GOOD',
  requestedPickupLatitude: 38.5, requestedPickupLongitude: 27.1, requestedDestinationLatitude: 38.45, requestedDestinationLongitude: 27.2,
  pickupLatitude: 38.501, pickupLongitude: 27.101, dropoffLatitude: 38.451, dropoffLongitude: 27.201,
  pickupWalkMeters: 150, destinationWalkMeters: 200, pickupRouteOffsetMeters: 1000, dropoffRouteOffsetMeters: 9000,
  pickupPointType: 'MAIN_STREET', dropoffPointType: 'MAIN_STREET', routeDistanceMeters: 20000, routeDurationSeconds: 1800,
  routePath: [{ latitude: 38.6076, longitude: 27.0703 }, { latitude: 38.449, longitude: 27.2048 }],
};

test('yasak yer nedenini yazar ve itiraz alır; belirsiz yolda uyarı onaylanmadan talep gitmez', async ({ page }) => {
  let verdict: object = { verdict: 'FORBIDDEN', reason: 'FAST_ROAD' };
  let sent: Record<string, unknown> | null = null;
  await page.route('**/api/routes/matches', (route) => route.fulfill({ json: [MATCH] }));
  await page.route('**/api/routes/*/own-stop', (route) => route.fulfill({ json: verdict }));
  await page.route('**/api/routes/requests', async (route) => {
    if (route.request().method() !== 'POST') return route.fallback();
    sent = route.request().postDataJSON();
    return route.fulfill({ status: 409, json: { status: 409, code: 'CONFLICT', message: 'deneme' } });
  });

  await login(page, 'yolcu.koprualti@ornek-sirket.example');
  await savePlaces(page);
  await page.goto('/transport');
  await page.getByRole('button', { name: 'Sürücüleri bul' }).click();
  await page.getByRole('button', { name: 'Rotayı göster' }).click();

  const send = page.getByRole('button', { name: 'Onayla ve talep gönder' });
  const own = page.getByLabel('Tam işaretlediğim yerde bineyim');
  await expect(send).toBeEnabled();

  await own.check();
  await expect(page.getByText('Burası hızlı yol. Yalnızca otobüs durağında yolcu alınabilir.')).toBeVisible();
  await expect(send).toBeDisabled();
  await page.getByRole('button', { name: 'Hata olduğunu düşünüyor musunuz?' }).click();
  await expect(page.getByText('Bize ulaştı, inceleyeceğiz. O zamana kadar burası kapalı.')).toBeVisible();
  await expect(send).toBeDisabled();

  // Aynı kartı yeniden aç: bu kez yolun türü belirsiz
  verdict = { verdict: 'DOUBTFUL', reason: 'UNCLEAR_ROAD' };
  await page.reload();
  await page.getByRole('button', { name: 'Sürücüleri bul' }).click();
  await page.getByRole('button', { name: 'Rotayı göster' }).click();
  await own.check();
  await expect(page.getByText(/Burası hızlı yol olabilir/)).toBeVisible();
  await expect(send).toBeDisabled();
  await page.getByLabel('Eminim, araç burada güvenle durabilir').check();
  await expect(send).toBeEnabled();
  await send.click();
  await expect.poll(() => sent).toMatchObject({ ownPickup: true, ownPickupConfirmed: true });
});
