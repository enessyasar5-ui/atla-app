import { TermsGate } from '../features/privacy/privacy';
import { useEffect, useRef } from 'react';
import axios from 'axios';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { fetchProfile } from '../lib/api';
import { useAppStore } from '../store/app-store';
import { useT } from '../lib/i18n';
import { BottomNav } from './bottom-nav';
import { runThemeSwitchTransition } from '../lib/motion';

export function AppShell() {
  const t = useT();
  const navigate = useNavigate();
  const location = useLocation();
  const token = useAppStore((state) => state.token);
  const mode = useAppStore((state) => state.mode);
  const theme = useAppStore((state) => state.theme);
  const profile = useAppStore((state) => state.profile);
  const setMode = useAppStore((state) => state.setMode);
  const setProfile = useAppStore((state) => state.setProfile);
  const logout = useAppStore((state) => state.logout);

  const profileQuery = useQuery({
    queryKey: ['profile'],
    queryFn: fetchProfile,
    enabled: Boolean(token),
    retry: 1,
    refetchOnReconnect: true,
    // Backend geçici kapalıysa (örn. yeniden başlatma) hata durumunda kendini toparlasın
    refetchInterval: (query) => (query.state.status === 'error' ? 5000 : false),
  });

  useEffect(() => {
    const status = axios.isAxiosError(profileQuery.error) ? profileQuery.error.response?.status : undefined;

    if (status === 401 || status === 403) {
      logout();
      navigate('/auth', { replace: true });
    }
  }, [logout, navigate, profileQuery.error]);

  useEffect(() => {
    if (profileQuery.data) {
      setProfile(profileQuery.data);
      const backendMode = profileQuery.data.activeContext === 'COMPANY' ? 'corporate' : 'individual';
      if (backendMode !== mode) {
        setMode(backendMode);
      }
    }
  }, [mode, profileQuery.data, setMode, setProfile]);

  // Tema veya Bireysel/Kurumsal mod değişince renkler bir anda değil, yumuşakça dönsün (ilk açılış hariç).
  const isFirstRender = useRef(true);
  useEffect(() => {
    if (isFirstRender.current) {
      isFirstRender.current = false;
      return;
    }
    runThemeSwitchTransition();
  }, [theme, mode]);

  const resolvedProfile = profile ?? profileQuery.data ?? null;

  // Tema tercihi her iki modda da geçerli: kurumsal modun koyu hali lacivert palet,
  // açık hali bireysel modla aynı açık palet.
  const shellTheme =
    theme === 'dark'
      ? mode === 'corporate'
        ? 'corporate bg-[var(--corp-bg)] text-white'
        : 'dark-mode bg-[var(--koyu-zemin)] text-white'
      : 'bg-[var(--zemin)] text-[var(--baslik)]';

  if (profileQuery.isLoading && !resolvedProfile) {
    return (
      <div className={`min-h-screen ${shellTheme}`}>
        <div className="mx-auto flex min-h-screen max-w-[480px] items-center justify-center px-4">
          <div className="w-full rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)] p-6 text-center">
            <p className="text-sm text-[var(--altmetin)]">{t('Uygulama hazirlaniyor...')}</p>
          </div>
        </div>
      </div>
    );
  }

  if (profileQuery.error && !resolvedProfile) {
    return (
      <div className={`min-h-screen ${shellTheme}`}>
        <div className="mx-auto flex min-h-screen max-w-[480px] items-center justify-center px-4">
          <div className="w-full rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)] p-6 text-center">
            <p className="text-sm text-[var(--altmetin)]">
              {t('Backend baglantisi bekleniyor. Profil akisi acilinca sayfa kendini toparlayacak.')}
            </p>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className={`min-h-screen transition-colors duration-200 ${shellTheme}`}>
      <div className="mx-auto min-h-screen max-w-[480px] px-4 pb-[76px] pt-3">
        {mode === 'corporate' && (
          <header className="mb-4 flex justify-end text-xs text-[var(--baslik)]">
            <div className="flex items-center gap-2 rounded-full border border-[var(--kenar)] px-3 py-1">
              <span className="inline-flex h-5 w-5 items-center justify-center rounded-full bg-[var(--ana)] text-[10px] font-semibold text-[var(--ana-yazi)]">
                {resolvedProfile?.companyName?.slice(0, 1) ?? 'K'}
              </span>
              <span className="text-[11px]">{t('{sirket} kilitli', { sirket: resolvedProfile?.companyName ?? t('Sirket') })}</span>
            </div>
          </header>
        )}

        <div key={location.pathname} className="motion-page">
          {/* Güncel koşullar kabul edilmemişse bir kez onay (özellik: privacy) */}
          <TermsGate />
          <Outlet context={{ profile: resolvedProfile }} />
        </div>
      </div>

      <BottomNav />
    </div>
  );
}
