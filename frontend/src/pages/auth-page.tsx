import { useState } from 'react';
import { useMutation } from '@tanstack/react-query';
import { Navigate, useNavigate } from 'react-router-dom';
import { login, register } from '../lib/api';
import { useAppStore } from '../store/app-store';
import { useT } from '../lib/i18n';
import { Logo } from '../components/logo';
import { Link } from 'react-router-dom';

const inputClass =
  'h-[42px] rounded-[14px] border border-[var(--kenar)] bg-[var(--kart)] px-4 text-sm text-[var(--baslik)] outline-none placeholder:text-[var(--altmetin)]';

export function AuthPage() {
  const t = useT();
  const navigate = useNavigate();
  const token = useAppStore((state) => state.token);
  const setToken = useAppStore((state) => state.setToken);
  // Davet linki: /auth?davet=KOD → kayıt formu açık ve kod dolu gelir (özellik: referral)
  const inviteFromLink = new URLSearchParams(window.location.search).get('davet') ?? '';
  const [isRegister, setIsRegister] = useState(Boolean(inviteFromLink));
  const [form, setForm] = useState({
    inviteCode: inviteFromLink.toUpperCase(),
    acceptTerms: false,
    acceptLocation: true,
    fullName: '',
    phone: '',
    // Demo hesap yalnızca geliştirme sunucusunda dolu gelir; yayın derlemesinde alanlar boş.
    email: import.meta.env.DEV ? 'demo@ornek-sirket.example' : '',
    password: import.meta.env.DEV ? '123456' : '',
  });
  const [message, setMessage] = useState<string | null>(null);

  const loginMutation = useMutation({
    mutationFn: login,
    onSuccess: (data) => {
      setToken(data.token);
      navigate('/profile', { replace: true });
    },
    onError: (error) => {
      const e = error as { response?: { status?: number }; code?: string };
      if (!e.response) {
        // Sunucudan yanit yok = aglara erisilemiyor / timeout (sifre sorunu degil).
        setMessage(t('Sunucuya ulasilamadi. Internet baglantisini kontrol et.'));
      } else if (e.response.status === 401 || e.response.status === 403) {
        setMessage(t('Giris basarisiz. E-posta veya sifre hatali.'));
      } else {
        setMessage(t('Giris basarisiz (sunucu hatasi {kod}).', { kod: e.response.status ?? '?' }));
      }
    },
  });

  const registerMutation = useMutation({
    mutationFn: register,
    onSuccess: async () => {
      setMessage(t('Kayit olusturuldu. Hesabina giris yapiliyor...'));
      await loginMutation.mutateAsync({
        email: form.email,
        password: form.password,
      });
    },
    onError: () => {
      setMessage(t('Kayit tamamlanamadi. E-posta zaten kullaniliyor olabilir.'));
    },
  });

  if (token) {
    return <Navigate to="/profile" replace />;
  }

  return (
    <main className="mx-auto flex min-h-screen max-w-[480px] flex-col px-4 py-5">
      <div className="mb-8 flex items-center justify-between text-xs text-[var(--baslik)]">
        <span>9:41</span>
        <span>100%</span>
      </div>

      <section className="space-y-5 px-2 pt-8 text-center">
        <Logo className="mx-auto h-14 w-auto" />
        <div className="space-y-2">
          <h1 className="text-[28px] font-semibold text-[var(--baslik)]">{t('Hos geldin')}</h1>
          <p className="text-sm text-[var(--altmetin)]">{t('Devam etmek icin giris yap')}</p>
        </div>
      </section>

      <section className="mt-8 space-y-4">
        <div className="flex rounded-[14px] border border-[var(--kenar)] p-1">
          <button
            type="button"
            className={`h-10 flex-1 rounded-[12px] text-sm font-medium ${
              !isRegister ? 'bg-[var(--ana)] text-[var(--ana-yazi)]' : 'text-[var(--altmetin)]'
            }`}
            onClick={() => {
              setMessage(null);
              setIsRegister(false);
            }}
          >
            {t('Giris')}
          </button>
          <button
            type="button"
            className={`h-10 flex-1 rounded-[12px] text-sm font-medium ${
              isRegister ? 'bg-[var(--ana)] text-[var(--ana-yazi)]' : 'text-[var(--altmetin)]'
            }`}
            onClick={() => {
              setMessage(null);
              setIsRegister(true);
            }}
          >
            {t('Kayit')}
          </button>
        </div>

        <div className="space-y-3">
          {isRegister ? (
            <>
              <input
                className={inputClass}
                placeholder={t('Ad Soyad')}
                value={form.fullName}
                onChange={(event) => setForm((current) => ({ ...current, fullName: event.target.value }))}
              />
              <input
                className={inputClass}
                placeholder={t('Telefon')}
                value={form.phone}
                onChange={(event) => setForm((current) => ({ ...current, phone: event.target.value }))}
              />
              <input
                className={inputClass}
                placeholder={t('Davet kodu (isteğe bağlı)')}
                autoCapitalize="characters"
                value={form.inviteCode}
                onChange={(event) => setForm((current) => ({ ...current, inviteCode: event.target.value.toUpperCase().slice(0, 12) }))}
              />
              <label className="flex items-start gap-2 px-1 text-xs text-[var(--baslik)]">
                <input
                  type="checkbox"
                  checked={form.acceptTerms}
                  onChange={(event) => setForm((current) => ({ ...current, acceptTerms: event.target.checked }))}
                  className="mt-0.5"
                />
                <span>
                  <Link to="/yasal/kosullar" className="underline">{t('Kullanım koşullarını')}</Link>{' '}
                  {t('ve')}{' '}
                  <Link to="/yasal/aydinlatma" className="underline">{t('aydınlatma metnini')}</Link>{' '}
                  {t('okudum, kabul ediyorum.')}
                </span>
              </label>
              <label className="flex items-start gap-2 px-1 text-xs text-[var(--baslik)]">
                <input
                  type="checkbox"
                  checked={form.acceptLocation}
                  onChange={(event) => setForm((current) => ({ ...current, acceptLocation: event.target.checked }))}
                  className="mt-0.5"
                />
                <span>{t('Yolculuk sırasında konumumun işlenmesine açık rıza veriyorum (eşleşme ve canlı takip için gerekli).')}</span>
              </label>
            </>
          ) : null}

          <input
            className={inputClass}
            placeholder="Email"
            type="email"
            inputMode="email"
            autoCapitalize="none"
            autoCorrect="off"
            spellCheck={false}
            value={form.email}
            onChange={(event) => setForm((current) => ({ ...current, email: event.target.value }))}
          />
          <input
            className={inputClass}
            placeholder={t('Sifre')}
            type="password"
            value={form.password}
            onChange={(event) => setForm((current) => ({ ...current, password: event.target.value }))}
          />
        </div>

        {message ? <p className="text-sm text-[var(--altmetin)]">{message}</p> : null}

        <button
          type="button"
          className="h-[42px] w-full rounded-[14px] bg-[var(--ana)] text-sm font-semibold text-[var(--ana-yazi)]"
          onClick={() =>
            isRegister
              ? registerMutation.mutate({ ...form, email: form.email.trim().toLowerCase() })
              : loginMutation.mutate({
                  email: form.email.trim().toLowerCase(),
                  password: form.password,
                })
          }
          disabled={loginMutation.isPending || registerMutation.isPending || (isRegister && !form.acceptTerms)}
        >
          {loginMutation.isPending || registerMutation.isPending
            ? t('Hazirlaniyor...')
            : isRegister
              ? t('Kayit ol')
              : t('Giris yap')}
        </button>

        <div className="py-1 text-center text-sm text-[var(--altmetin)]">{t('veya')}</div>

        <button
          type="button"
          className="h-[42px] w-full rounded-[14px] border border-[var(--kenar)] bg-transparent text-sm font-medium text-[var(--baslik)]"
          onClick={() => setMessage(t('Google ile giris butonu hazir. Baglanti sonra eklenebilir.'))}
        >
          {t('Google ile devam et')}
        </button>

        <p className="text-center text-sm text-[var(--altmetin)]">
          <button
            type="button"
            className="text-sm text-[var(--altmetin)]"
            onClick={() => {
              setMessage(null);
              setIsRegister((current) => !current);
            }}
          >
            {isRegister ? t('Zaten hesabin var mi? Giris yap') : t('Hesabin yok mu? Kayit ol')}
          </button>
        </p>
      </section>
    </main>
  );
}
