import { useT } from '../../lib/i18n';
import { POINT_BRAND } from '../../lib/points';
import { PHONE } from './parts';

// ── Sürüş Özeti ──────────────────────────────────────────────────────────────

interface SummaryProps {
  passengers: number;
  points: number;
  km: number;
  onDone: () => void;
}

export function TripSummaryScreen({ passengers, points, km, onDone }: SummaryProps) {
  const t = useT();
  return (
    <div className={`${PHONE} flex items-center justify-center px-6`} style={{ zIndex: 10, background: 'var(--zemin)' }}>
      <div className="w-full overflow-hidden rounded-[28px] border border-[var(--kenar)] bg-[var(--kart)] shadow-xl shadow-black/10">
        <div className="p-6 text-center">
          <p className="text-3xl">🎉</p>
          <p className="mt-2 text-[11px] uppercase tracking-[0.18em] text-[var(--altmetin)]">{t('Sürüş tamamlandı')}</p>
          <div className="mt-4 grid grid-cols-3 gap-2 text-center">
            <div className="rounded-[16px] bg-[var(--zemin)] p-3">
              <p className="text-lg font-bold text-[var(--baslik)]">{passengers}</p>
              <p className="text-[10px] text-[var(--altmetin)]">{t('Yolcu')}</p>
            </div>
            <div className="rounded-[16px] bg-[var(--zemin)] p-3">
              <p className="text-lg font-bold text-[var(--ikincil)]">+{points}</p>
              <p className="text-[10px] text-[var(--altmetin)]">{POINT_BRAND}</p>
            </div>
            <div className="rounded-[16px] bg-[var(--zemin)] p-3">
              <p className="text-lg font-bold text-[var(--baslik)]">{km}km</p>
              <p className="text-[10px] text-[var(--altmetin)]">{t('Mesafe')}</p>
            </div>
          </div>
          <button type="button" onClick={onDone} className="mt-5 w-full rounded-[16px] bg-[var(--ana)] py-3.5 text-sm font-semibold text-[var(--ana-yazi)]">{t('Tamam')}</button>
        </div>
      </div>
    </div>
  );
}
