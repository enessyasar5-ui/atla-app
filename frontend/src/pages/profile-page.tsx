import { useMemo, useState } from 'react';
import { useMyRating } from '../features/trip-rating/use-my-rating';
import { EmergencyContactForm } from '../features/trip-safety/trip-safety';
import { disablePush, enablePush } from '../features/push/push';
import { CompanyJoinCard } from '../features/company-invite/company-invite';
import { NoticesCard } from '../features/notices/notices';
import { ReferralCard } from '../features/referral/referral';
import { PrivacySettings } from '../features/privacy/privacy';
import { BlockedPeopleCard } from '../features/user-block/user-block';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate, useOutletContext } from 'react-router-dom';
import { fetchEvents, fetchReservations, updateContext } from '../lib/api';
import { POINT_BRAND } from '../lib/points';
import { useAppStore } from '../store/app-store';
import { useT } from '../lib/i18n';
import type { AppMode, ProfileResponse } from '../types/api';
import { SettingRow } from '../components/setting-row';
import { StatCard } from '../components/stat-card';
import { SegmentedControl } from '../components/segmented-control';

interface ShellContext {
  profile: ProfileResponse;
}

export function ProfilePage() {
  const t = useT();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const { profile } = useOutletContext<ShellContext>();
  const mode = useAppStore((state) => state.mode);
  const setMode = useAppStore((state) => state.setMode);
  const theme = useAppStore((state) => state.theme);
  const setTheme = useAppStore((state) => state.setTheme);
  const language = useAppStore((state) => state.language);
  const setLanguage = useAppStore((state) => state.setLanguage);
  const notificationsEnabled = useAppStore((state) => state.notificationsEnabled);
  const toggleStoreNotifications = useAppStore((state) => state.toggleNotifications);
  const [pushMessage, setPushMessage] = useState<string | null>(null);
  // Bildirim aç/kapat: telefon/tarayıcı izni + Web Push aboneliği (özellik: push)
  async function toggleNotifications() {
    setPushMessage(null);
    if (notificationsEnabled) {
      await disablePush();
      toggleStoreNotifications();
      return;
    }
    try {
      const result = await enablePush();
      if (result === 'enabled') {
        toggleStoreNotifications();
      } else {
        setPushMessage(result === 'denied'
          ? t('Bildirim izni verilmedi. Tarayıcı ayarlarından izin verebilirsin.')
          : t('Bu cihazda anlık bildirim kullanılamıyor.'));
      }
    } catch {
      setPushMessage(t('Bildirimler açılamadı.'));
    }
  }
  const logout = useAppStore((state) => state.logout);

  const reservationsQuery = useQuery({
    queryKey: ['reservations'],
    queryFn: fetchReservations,
  });

  // "Yaklaşan Etkinlik" kartı (kurumsal) için gerçek şirket etkinlikleri.
  const companyEventsQuery = useQuery({
    queryKey: ['events', 'corporate'],
    queryFn: () => fetchEvents('corporate'),
    enabled: mode === 'corporate',
  });

  const ratingQuery = useMyRating(profile?.id);

  const modeMutation = useMutation({
    mutationFn: updateContext,
    onSuccess: (data, nextMode) => {
      useAppStore.getState().setProfile(data);
      setMode(nextMode);
      queryClient.invalidateQueries({ queryKey: ['events'] });
      queryClient.invalidateQueries({ queryKey: ['profile'] });
    },
  });
  const noCompany = (modeMutation.error as { response?: { data?: { code?: string } } } | null)
    ?.response?.data?.code === 'COMPANY_MEMBERSHIP_REQUIRED';

  const [now] = useState(() => Date.now());
  const stats = useMemo<{ label: string; value: string; accent?: 'puan' | 'ana' | 'ikincil' }[]>(() => {
    const reservations = reservationsQuery.data ?? [];
    // Aktif rezervasyon = iptal/red/süresi dolmamış, hâlâ geçerli statüler. (Her iki modda gerçek.)
    const activeReservationStatuses = ['PENDING', 'APPROVED', 'AWAITING_PAYMENT', 'CONFIRMED'];
    const activeReservationCount = reservations.filter((r) => activeReservationStatuses.includes(r.status)).length;
    const activeReservationCard = { label: t('Aktif Rezervasyon'), value: String(activeReservationCount) };

    if (mode === 'corporate') {
      // Şirket sıralaması (carpool/katılım liderlik tablosu): geçici placeholder, kullanıcıya sabit.
      const companyRank = 1 + (profile.id % 12); // #1–#12
      // Yaklaşan etkinlik: GERÇEK — gelecek tarihli şirket etkinliklerinin sayısı.
      const upcomingCompanyEvents = (companyEventsQuery.data ?? [])
        .filter((event) => new Date(event.eventDate).getTime() > now).length;
      const co2Saved = 12 + (profile.id % 40); // placeholder kg
      return [
        { label: t('Sıralama'), value: `#${companyRank}`, accent: 'ana' as const },
        { label: t('Yaklaşan Etkinlik'), value: String(upcomingCompanyEvents), accent: 'ikincil' as const },
        activeReservationCard,
        { label: t('CO2 Tasarrufu'), value: `${co2Saved} kg`, accent: 'ikincil' as const },
      ];
    }

    // Bireysel mod. Atla Puan: sürücüde gerçek bakiye; yolcuda backend kazanımı yok → fake (dokunma kararı).
    const points = (profile.driverRewardProgramEnabled
      ? profile.driverRewardPointBalance
      : 1240 + reservations.length * 180) + (profile.bonusPoints ?? 0); // + davet ödülleri (referral)
    const subscriptionDaysLeft = profile.subscriptionEndDate
      ? Math.max(0, Math.ceil((new Date(profile.subscriptionEndDate).getTime() - now) / 86_400_000))
      : 0;
    // Gerçek ortalama (özellik: trip-rating); henüz puan yoksa "Yeni"
    const userRating = ratingQuery.data?.average != null
      ? `${ratingQuery.data.average.toFixed(1)} (${ratingQuery.data.count})`
      : t('Yeni');
    return [
      { label: POINT_BRAND, value: `${points} P`, accent: 'puan' as const },
      { label: t('Abonelik'), value: subscriptionDaysLeft > 0 ? t('{gun} gün', { gun: subscriptionDaysLeft }) : t('Yok'), accent: 'ikincil' as const },
      activeReservationCard,
      { label: t('Kullanıcı Puanı'), value: userRating, accent: 'ikincil' as const },
    ];
  }, [t, mode, profile.id, profile.subscriptionEndDate, profile.bonusPoints, profile.driverRewardPointBalance, profile.driverRewardProgramEnabled, reservationsQuery.data, companyEventsQuery.data, ratingQuery.data, now]);

  const roleLabel = profile.driverStatus === 'APPROVED' ? t('Sürücü') : t('Yolcu');

  function handleModeChange(nextMode: AppMode) {
    modeMutation.mutate(nextMode);
  }

  function handleLogout() {
    logout();
    queryClient.clear();
    navigate('/auth', { replace: true });
  }

  return (
    <div className="space-y-5">
      <section className="space-y-4">
        <div className="space-y-1">
          <h1 className="text-[24px] font-semibold text-[var(--baslik)]">{t('Profil')}</h1>
        </div>

        <NoticesCard />

        <div className="flex items-center gap-3">
          <div className="flex h-14 w-14 items-center justify-center rounded-full bg-[var(--kart)] text-lg font-semibold text-[var(--baslik)]">
            {profile.fullName
              .split(' ')
              .map((part) => part[0])
              .join('')
              .slice(0, 1)
              .toUpperCase()}
          </div>
          <div className="space-y-1">
            <h2 className="text-lg font-semibold text-[var(--baslik)]">{profile.fullName}</h2>
            <p className="text-sm text-[var(--altmetin)]">{profile.companyName ?? t('Bireysel')}</p>
            <p className="text-sm text-[var(--altmetin)]">{roleLabel}</p>
          </div>
        </div>

        <div className="space-y-2">
          <div className="flex items-center justify-between">
            <span className="text-sm font-medium text-[var(--baslik)]">{t('Mod Seçimi')}</span>
            {mode === 'corporate' ? <span className="text-xs text-[var(--altmetin)]">{t('Şirket')}</span> : null}
          </div>
          <SegmentedControl<AppMode>
            options={[
              { value: 'individual', label: t('Bireysel') },
              { value: 'corporate', label: t('Şirket') },
            ]}
            value={mode}
            onChange={handleModeChange}
            disabled={modeMutation.isPending}
          />
          {modeMutation.isError && (
            <p className="text-xs text-[var(--altmetin)]">
              {noCompany ? t('Şirket modu için şirket üyeliği gerekli.') : t('Mod değiştirilemedi. Tekrar dene.')}
            </p>
          )}
        </div>
      </section>

      <section className="space-y-3">
        <div className="grid grid-cols-2 gap-3">
          {stats.map((stat) => (
            <StatCard key={stat.label} label={stat.label} value={stat.value} accent={stat.accent} />
          ))}
        </div>
      </section>

      <section className="space-y-3">
        <SettingRow
          label={t('Bildirimler')}
          description={notificationsEnabled ? t('Açık') : t('Kapalı')}
          control={
            <button
              type="button"
              className={`h-8 rounded-[10px] px-3 text-xs font-medium ${
                notificationsEnabled
                  ? 'bg-[var(--ikincil)] text-white'
                  : 'border border-[var(--kenar)] text-[var(--baslik)]'
              }`}
              onClick={toggleNotifications}
            >
              {notificationsEnabled ? t('Açık') : t('Kapalı')}
            </button>
          }
        />
        {pushMessage && <p className="px-1 text-xs text-[var(--altmetin)]">{pushMessage}</p>}

        <SettingRow
          label={t('Dil')}
          description={language === 'TR' ? t('Türkçe') : t('İngilizce')}
          control={
            <SegmentedControl
              size="sm"
              options={[
                { value: 'TR', label: 'TR' },
                { value: 'EN', label: 'EN' },
              ]}
              value={language}
              onChange={setLanguage}
            />
          }
        />

        <SettingRow
          label={t('Tema')}
          description={theme === 'light' ? t('Aydınlık') : t('Koyu')}
          control={
            <button
              type="button"
              className={`h-8 rounded-[10px] px-3 text-xs font-medium ${
                theme === 'dark'
                  ? 'bg-[var(--ikincil)] text-white'
                  : 'border border-[var(--kenar)] text-[var(--baslik)]'
              }`}
              onClick={() => setTheme(theme === 'light' ? 'dark' : 'light')}
            >
              {theme === 'light' ? t('Aydınlık') : t('Koyu')}
            </button>
          }
        />
      </section>

      {profile.role === 'ADMIN' && (
        <Link to="/yonetim" className="block rounded-[14px] border border-[var(--kenar)] bg-[var(--kart)] py-3 text-center text-sm font-semibold text-[var(--baslik)]">
          {t('Yönetim ekranını aç')}
        </Link>
      )}

      <CompanyJoinCard companyName={profile.companyName} />

      <ReferralCard />

      <EmergencyContactForm />

      <BlockedPeopleCard />
      <PrivacySettings />

      <button
        type="button"
        className="h-[42px] w-full rounded-[14px] bg-[var(--ana)] text-sm font-semibold text-[var(--ana-yazi)]"
        onClick={handleLogout}
      >
        {t('Çıkış yap')}
      </button>
    </div>
  );
}
