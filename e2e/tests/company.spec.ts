import { expect, test } from '@playwright/test';
import { acceptUpdatedTermsIfAsked, login, USERS } from './helpers';

test.describe('Şirkete katılma', () => {
  test('şirketi olmayan kişi kod alanını görür; yanlış kod nedenini yazar ve şirket modu açılmaz', async ({ page }) => {
    await page.goto('/auth');
    await page.getByRole('button', { name: 'Kayit', exact: true }).click();
    await page.getByPlaceholder('Ad Soyad').fill('Kodsuz Kisi');
    await page.getByPlaceholder('Telefon').fill('05550002244');
    await page.getByPlaceholder('Email').fill(`e2e-sirket-${Date.now()}@example.com`);
    await page.getByPlaceholder('Sifre').fill('Test-Password-123');
    await page.getByText('okudum, kabul ediyorum.').click();
    await page.getByRole('button', { name: 'Kayit ol' }).click();
    await expect(page).toHaveURL(/\/profile$/);
    await acceptUpdatedTermsIfAsked(page);

    await page.getByLabel('Şirket davet kodu').fill('yanlis22');
    await page.getByRole('button', { name: 'Katıl', exact: true }).click();
    await expect(page.getByText('Kod geçersiz, süresi dolmuş ya da kullanım hakkı bitmiş.')).toBeVisible();

    await page.getByRole('button', { name: 'Sirket', exact: true }).click();
    await expect(page.getByText('Şirket modu için şirket üyeliği gerekli.')).toBeVisible();
  });

  test('şirketi olan kişi kod alanını görmez', async ({ page }) => {
    await login(page, USERS.demo);
    await expect(page.getByText('Ornek Sirket')).toBeVisible();
    await expect(page.getByLabel('Şirket davet kodu')).toBeHidden();
  });
});
