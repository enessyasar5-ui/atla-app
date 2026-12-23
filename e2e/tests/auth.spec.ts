import { expect, test } from '@playwright/test';
import { acceptUpdatedTermsIfAsked, login, USERS } from './helpers';

test.describe('Giriş ve kayıt', () => {
  test('yanlış parola hata gösterir, oturum açmaz', async ({ page }) => {
    await page.goto('/auth');
    await page.getByPlaceholder('Email').fill(USERS.demo);
    await page.getByPlaceholder('Şifre').fill('yanlis-parola');
    await page.getByRole('button', { name: 'Giriş yap' }).click();
    await expect(page.getByText('Giriş başarısız. E-posta veya şifre hatalı.')).toBeVisible();
    await expect(page).toHaveURL(/\/auth$/);
  });

  test('doğru parola profile götürür; çıkış yapınca korumalı sayfa açılmaz', async ({ page }) => {
    await login(page, USERS.demo);
    await expect(page.getByText('Demo Calisan')).toBeVisible();
    await page.getByRole('button', { name: 'Çıkış yap' }).click();
    await expect(page).toHaveURL(/\/auth$/);
    await page.goto('/profile');
    await expect(page).toHaveURL(/\/auth$/);
  });

  test('kayıt, koşullar onaylanmadan gönderilemez; onaylanınca hesap açılır', async ({ page }) => {
    await page.goto('/auth');
    await page.getByRole('button', { name: 'Kayıt', exact: true }).click();
    const email = `e2e-${Date.now()}@example.com`;
    await page.getByPlaceholder('Ad Soyad').fill('Uctan Uca');
    await page.getByPlaceholder('Telefon').fill('05550002233');
    await page.getByPlaceholder('Email').fill(email);
    await page.getByPlaceholder('Şifre').fill('Test-Password-123');

    const submit = page.getByRole('button', { name: 'Kayıt ol' });
    await expect(submit).toBeDisabled();
    await page.getByText('okudum, kabul ediyorum.').click();
    await expect(submit).toBeEnabled();
    await submit.click();
    await expect(page).toHaveURL(/\/profile$/);
    await acceptUpdatedTermsIfAsked(page);
    await expect(page.getByText('Uctan Uca')).toBeVisible();
  });

  test('davet linki kayıt formunu kod dolu açar', async ({ page }) => {
    await page.goto('/auth?davet=abc12345');
    await expect(page.getByPlaceholder('Davet kodu (isteğe bağlı)')).toHaveValue('ABC12345');
  });

  test('yasal metinler açılır ve taslak olduğu açıkça yazar', async ({ page }) => {
    await page.goto('/yasal/kosullar');
    await expect(page.getByRole('heading', { name: 'Kullanım Koşulları' })).toBeVisible();
    await expect(page.getByText(/TASLAK/)).toBeVisible();
    await page.goto('/yasal/aydinlatma');
    await expect(page.getByRole('heading', { name: /Aydınlatma Metni/ })).toBeVisible();
  });
});
