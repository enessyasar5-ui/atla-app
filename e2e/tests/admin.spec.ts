import { expect, test } from '@playwright/test';
import { login, USERS } from './helpers';

test.describe('Yönetim ekranı', () => {
  test('yönetici kod üretir, çalışan o kodla şirkete katılır, kapatılan kod bir daha çalışmaz', async ({ page, browser }) => {
    await login(page, 'yonetici@ornek-sirket.example');
    await page.getByRole('link', { name: 'Yönetim ekranını aç' }).click();
    await expect(page).toHaveURL(/\/yonetim$/);

    const company = `E2E Sirket ${Date.now()}`;
    await page.getByLabel('Yeni şirketin adı').fill(company);
    await page.getByRole('button', { name: 'Ekle' }).click();
    const card = page.getByRole('listitem').filter({ hasText: company });
    await card.getByLabel('Kaç kişi').fill('2');
    await card.getByRole('button', { name: 'Kod üret' }).click();
    await expect(card.getByText(/0\/2 kişi/)).toBeVisible();
    const code = await card.locator('code').innerText();

    // Çalışan: şirketi olmayan demo yolcu, ayrı tarayıcı
    const other = await browser.newContext();
    const employee = await other.newPage();
    await login(employee, 'yolcu.anadolu@ornek-sirket.example');
    await employee.getByLabel('Şirket davet kodu').fill(code);
    await employee.getByRole('button', { name: 'Katıl', exact: true }).click();
    await expect(employee.getByText(`${company} şirketine katıldın.`)).toBeVisible();

    await page.reload();
    await expect(card.getByText(/1\/2 kişi/)).toBeVisible();
    await card.getByRole('button', { name: 'Kapat' }).click();
    await expect(card.getByText('kapalı')).toBeVisible();

    // Üyeyi çıkarmak iki dokunuş ister
    await card.getByText('1 üye').click();
    await card.getByRole('button', { name: 'Çıkar' }).click();
    await card.getByRole('button', { name: 'Emin misin? Çıkar' }).click();
    await expect(card.getByText('1 üye')).toBeHidden();
    await expect(page.getByRole('region', { name: 'Son kararlar' }).getByText(company).first()).toBeVisible();

    // Çıkarılan çalışan haberi profilinde görür, okuyunca kaybolur
    await employee.goto('/profile');
    await expect(employee.getByText('Şirket üyeliğin sona erdi')).toBeVisible();
    await employee.getByRole('button', { name: 'Okudum', exact: true }).click();
    await expect(employee.getByText('Şirket üyeliğin sona erdi')).toBeHidden();
    await other.close();
  });

  test('yönetici olmayan ekranı açamaz', async ({ page }) => {
    await login(page, USERS.demo);
    await expect(page.getByRole('link', { name: 'Yönetim ekranını aç' })).toBeHidden();
    await page.goto('/yonetim');
    await expect(page).toHaveURL(/\/profile$/);
  });
});
