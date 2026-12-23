import { type ReactNode } from 'react';
import { useT } from '../../lib/i18n';
import { MapBackdrop, PHONE, SHEET } from './parts';

type DriverCommuteTarget = 'home' | 'work';

interface DriverCommuteLocationEndpoint {
  latitude: number;
  longitude: number;
  address: string;
  placeId?: string;
}

// ── Durum 1: Boşta ───────────────────────────────────────────────────────────

interface IdleProps {
  mapSlot?: ReactNode;
  homeLocation: DriverCommuteLocationEndpoint | null;
  workLocation: DriverCommuteLocationEndpoint | null;
  commuteReady: boolean;
  totalPoints: number;
  candidatesLoading: boolean;
  selectedDirection: 'toWork' | 'toHome';
  onGoToWork: () => void;
  onGoHome: () => void;
  onEditLocation: (t: DriverCommuteTarget) => void;
}

export function DriverIdleScreen({
  mapSlot, homeLocation, workLocation, commuteReady,
  totalPoints, candidatesLoading, selectedDirection,
  onGoToWork, onGoHome, onEditLocation,
}: IdleProps) {
  const t = useT();
  return (
    <div className={PHONE} style={{ zIndex: 10, background: 'var(--zemin)' }}>
      <MapBackdrop mapSlot={mapSlot} />

      {/* Üst başlık */}
      <div className="absolute left-0 right-0 top-0 z-30 flex items-center justify-between bg-gradient-to-b from-[var(--kart)] to-transparent px-4 pb-6 pt-11">
        <div>
          <h1 className="text-lg font-bold text-[var(--baslik)]">{t('Ulaşım')}</h1>
          <p className="text-xs text-[var(--altmetin)]">{t('Sürücü paneli')}</p>
        </div>
        <div className="rounded-full border border-[var(--kenar)] bg-[var(--kart)]/90 px-3 py-1.5 text-sm font-semibold text-[var(--baslik)] backdrop-blur">
          ⭐ {totalPoints}
        </div>
      </div>

      {/* Alt sheet */}
      <div className={`${SHEET} p-4`}>
        {!commuteReady && (
          <div className="mb-3 rounded-[16px] border border-[var(--ana)]/25 bg-[var(--ana)]/8 px-4 py-3 text-sm text-[var(--baslik)]">
            {t('Sürüşe başlamak için önce ev ve iş konumunu kaydet.')}
          </div>
        )}

        <p className="mb-2 text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--altmetin)]">{t('Nereye?')}</p>
        <div className="grid grid-cols-2 gap-2.5">
          <button
            type="button"
            onClick={onGoToWork}
            disabled={!commuteReady || candidatesLoading}
            className="flex flex-col gap-1 rounded-[18px] bg-[var(--ana)] px-4 py-4 text-left text-[var(--ana-yazi)] shadow-sm transition active:scale-[0.98] disabled:opacity-45"
          >
            <span className="text-2xl">💼</span>
            <span className="text-sm font-bold">{candidatesLoading && selectedDirection === 'toWork' ? t('Hesaplanıyor…') : t('İşe Git')}</span>
            <span className="line-clamp-1 text-[11px] text-white/80">{workLocation?.address ?? t('İş konumu')}</span>
          </button>
          <button
            type="button"
            onClick={onGoHome}
            disabled={!commuteReady || candidatesLoading}
            className="flex flex-col gap-1 rounded-[18px] bg-[var(--ikincil)] px-4 py-4 text-left text-white shadow-sm transition active:scale-[0.98] disabled:opacity-45"
          >
            <span className="text-2xl">🏠</span>
            <span className="text-sm font-bold">{candidatesLoading && selectedDirection === 'toHome' ? t('Hesaplanıyor…') : t('Eve Dön')}</span>
            <span className="line-clamp-1 text-[11px] text-white/80">{homeLocation?.address ?? t('Ev konumu')}</span>
          </button>
        </div>

        {/* Konum düzenleme */}
        <div className="mt-3 grid grid-cols-2 gap-2">
          {([
            ['home', t('Ev'), homeLocation],
            ['work', t('İş'), workLocation],
          ] as const).map(([target, label, location]) => (
            <button
              key={target}
              type="button"
              onClick={() => onEditLocation(target)}
              className="flex items-center justify-between gap-2 rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] px-3 py-2.5 text-left"
            >
              <span className="min-w-0">
                <span className="block text-xs font-semibold text-[var(--baslik)]">{label}</span>
                <span className="block truncate text-[11px] text-[var(--altmetin)]">{location?.address ?? t('Seçilmedi')}</span>
              </span>
              <span className="shrink-0 text-[11px] font-semibold text-[var(--ana-metin)]">{t('Düzenle')}</span>
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}
