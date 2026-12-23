import { type ReactNode } from 'react';
import { useT } from '../../lib/i18n';
import { POINT_BRAND } from '../../lib/points';
import { type RouteCandidateResponse } from '../../types/api';
import { minutesLabel } from './labels';
import { MapBackdrop, PHONE, SeatStepper, SectionTitle, SHEET } from './parts';

// ── Durum 2: Rota Seçimi ─────────────────────────────────────────────────────

interface RouteSelectionProps {
  mapSlot?: ReactNode;
  candidates: RouteCandidateResponse[];
  selectedKey: string | null;
  direction: 'toWork' | 'toHome';
  rewardPoints: number;
  seatCount: number;
  loading: boolean;
  saving: boolean;
  onSelect: (candidate: RouteCandidateResponse) => void;
  onSeatChange: (n: number) => void;
  onConfirm: () => void;
  onBack: () => void;
}

export function DriverRouteSelectionScreen({
  mapSlot, candidates, selectedKey, direction, rewardPoints, seatCount,
  loading, saving, onSelect, onSeatChange, onConfirm, onBack,
}: RouteSelectionProps) {
  const t = useT();
  const dirLabel = direction === 'toWork' ? t('İşe Gidiş') : t('Eve Dönüş');
  const baseDuration = candidates[0]?.durationSeconds ?? 0;
  const hasSelection = Boolean(selectedKey);

  return (
    <div className={PHONE} style={{ zIndex: 10, background: 'var(--zemin)' }}>
      <MapBackdrop mapSlot={mapSlot} />

      {/* Üst çubuk */}
      <div className="absolute left-0 right-0 top-0 z-30 flex items-center justify-between bg-gradient-to-b from-[var(--kart)] to-transparent px-4 pb-6 pt-11">
        <button type="button" onClick={onBack} className="rounded-full bg-[var(--kart)]/90 px-3 py-1.5 text-sm font-semibold text-[var(--ana-metin)] backdrop-blur">{t('← Geri')}</button>
        <div className="rounded-full bg-[var(--kart)]/90 px-4 py-1.5 text-sm font-semibold text-[var(--baslik)] backdrop-blur">{dirLabel}</div>
      </div>

      {/* Alt sheet */}
      <div className={`${SHEET} flex max-h-[72%] flex-col`}>
        <div className="px-4 pt-4">
          <SectionTitle>{t("Google'ın önerdiği rotalar")}</SectionTitle>
          <p className="mt-1 text-xs text-[var(--altmetin)]">{t('Önerilen rota seçili geldi. Haritadaki silik rotalara ya da aşağıdan birine dokunarak değiştirebilirsin.')}</p>
        </div>

        <div className="mt-3 flex-1 space-y-2 overflow-y-auto px-4">
          {loading && (
            <div className="rounded-[16px] border border-[var(--kenar)] bg-[var(--zemin)] p-4 text-sm text-[var(--altmetin)]">
              {t('Alternatif rotalar hesaplanıyor…')}
            </div>
          )}

          {!loading && candidates.length === 0 && (
            <div className="rounded-[16px] border border-[var(--kenar)] bg-[var(--zemin)] p-4">
              <p className="text-sm font-semibold text-[var(--baslik)]">{t('Rota bulunamadı')}</p>
              <p className="mt-1 text-xs text-[var(--altmetin)]">{t('Ev/iş konumlarını kontrol edip tekrar dene.')}</p>
            </div>
          )}

          {candidates.map((candidate, index) => {
            const selected = candidate.candidateKey === selectedKey;
            const durationMins = Math.round((candidate.durationSeconds ?? 0) / 60);
            const baseMins = Math.round(baseDuration / 60);
            const deviation = durationMins - baseMins;
            const stops = candidate.coveredStopCount;

            return (
              <button
                key={candidate.candidateKey}
                type="button"
                onClick={() => onSelect(candidate)}
                className={`w-full rounded-[18px] border p-3.5 text-left transition ${
                  selected ? 'border-[var(--ana)] bg-[var(--ana)]/10' : 'border-[var(--kenar)] bg-[var(--zemin)]'
                }`}
              >
                <div className="flex items-center justify-between gap-3">
                  <div className="flex items-center gap-3">
                    <span className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-sm font-bold ${
                      selected ? 'bg-[var(--ana)] text-[var(--ana-yazi)]' : 'border border-[var(--kenar)] bg-[var(--kart)] text-[var(--baslik)]'
                    }`}>
                      {index + 1}
                    </span>
                    <div>
                      <p className="text-sm font-semibold text-[var(--baslik)]">
                        {candidate.recommended ? t('Önerilen rota') : t('Alternatif {n}', { n: candidates.slice(0, index + 1).filter((item) => !item.recommended).length })}
                        {candidate.recommended && (
                          <span className="ml-2 rounded-full bg-[var(--ana)]/12 px-2 py-0.5 text-[10px] font-bold text-[var(--ana-metin)]">{t('Google önerisi')}</span>
                        )}
                        {deviation > 0 && <span className="ml-2 text-xs font-normal text-[var(--altmetin)]">{t('+{deviation} dk', { deviation })}</span>}
                      </p>
                      <p className="mt-0.5 text-xs text-[var(--altmetin)]">
                        {t('🚏 {stops} sanal durak', { stops })} · ⏱ {minutesLabel(candidate.durationSeconds)}
                      </p>
                    </div>
                  </div>
                  <span className={`shrink-0 rounded-full px-3 py-1 text-[11px] font-semibold ${
                    selected ? 'bg-[var(--ana)] text-[var(--ana-yazi)]' : 'bg-[var(--kart)] text-[var(--altmetin)]'
                  }`}>
                    {selected ? t('✓ Seçili') : t('Seç')}
                  </span>
                </div>
                {candidate.warning && (
                  <p className="mt-2 text-[11px] text-[var(--ana-metin)]">{candidate.warning}</p>
                )}
              </button>
            );
          })}
        </div>

        {/* Koltuk + başlat */}
        <div className="border-t border-[var(--kenar)] p-4">
          <div className="mb-3 flex items-center justify-between rounded-[16px] border border-[var(--kenar)] bg-[var(--zemin)] px-4 py-3">
            <div>
              <p className="text-sm font-semibold text-[var(--baslik)]">{t('Müsait koltuk')}</p>
              <p className="text-[11px] text-[var(--altmetin)]">{t('Bu sefer için')}</p>
            </div>
            <SeatStepper value={seatCount} disabled={saving} onChange={onSeatChange} />
          </div>
          <button
            type="button"
            disabled={!hasSelection || saving}
            onClick={onConfirm}
            className="w-full rounded-[18px] bg-[var(--ana)] py-4 text-base font-bold text-[var(--ana-yazi)] shadow-lg disabled:opacity-40"
          >
            {saving ? t('Başlatılıyor…') : t('▶ Sürüşü Başlat · {seatCount} koltuk', { seatCount })}
          </button>
          {rewardPoints > 0 && hasSelection && (
            <p className="mt-2 text-center text-[11px] text-[var(--altmetin)]">{t('Her yolcu için +{rewardPoints} {POINT_BRAND} kazanırsın', { rewardPoints, POINT_BRAND })}</p>
          )}
        </div>
      </div>
    </div>
  );
}
