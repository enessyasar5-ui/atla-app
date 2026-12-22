/**
 * Driver screen — modern ride-hailing layout.
 * Tam-ekran canlı harita arka plan + yüzen üst durum çubuğu + yüzen alt sheet.
 * Akış: idle → route-selection → active-trip → summary → idle
 * Harita `mapSlot` ile transport-page'ten gelir (gerçek Google Maps).
 * Her şey ulaşım bölümünde kalır: kapsayıcı `bottom-[52px]` ile bottom-nav görünür.
 */
import { useEffect, useRef, useState } from 'react';
import { POINT_BRAND } from '../../lib/points';
import { useT, type TFunction } from '../../lib/i18n';
import type { ReactNode } from 'react';
import { BottomSheet, type SheetState } from '../../components/bottom-sheet';
import { DriverBoardingPinEntry } from '../../features/boarding-pin/boarding-pin';
import { OwnStopNote } from '../../features/own-stop/own-stop';
import { SafetyActions } from '../../features/trip-safety/trip-safety';
import { ReportStopHazardButton } from '../../features/stop-hazards/stop-hazards';
import { api } from '../../lib/api';
import type {
  RideRequestResponse,
  RouteCandidateResponse,
  RouteOfferResponse,
} from '../../types/api';

// transport-page'in geçirdiği konum şekliyle yapısal olarak uyumlu yerel tipler
type DriverCommuteTarget = 'home' | 'work';
interface DriverCommuteLocationEndpoint {
  latitude: number;
  longitude: number;
  address: string;
  placeId?: string;
}

const PHONE = 'fixed top-0 bottom-[52px] left-1/2 -translate-x-1/2 w-full max-w-[480px] overflow-hidden';
const SHEET = 'absolute bottom-0 left-0 right-0 z-30 rounded-t-[24px] border-t border-[var(--kenar)] bg-[var(--kart)] shadow-[0_-10px_36px_rgba(0,0,0,0.16)]';

/** Dinamik eşleştirme: rota üstünde beliren yakın yolcu (WebSocket push). */
export interface DriverPassengerIntent {
  intentId: number;
  passengerId: number;
  passengerName: string;
  virtualStopId?: number | null;
  stopName: string;
  stopLatitude: number;
  stopLongitude: number;
  routeOfferId: number;
  distanceMeters: number;
}

// ── helpers ──────────────────────────────────────────────────────────────────

function metersLabel(m?: number | null) {
  if (!m) return '';
  return m < 1000 ? `${Math.round(m)}m` : `${(m / 1000).toFixed(1)}km`;
}

function minutesLabel(s?: number | null) {
  if (!s) return '—';
  const m = Math.round(s / 60);
  return m >= 60 ? `${Math.floor(m / 60)}s ${m % 60}dk` : `${m}dk`;
}

function kmLabel(m?: number | null) {
  if (!m) return '—';
  return `${(m / 1000).toFixed(1)} km`;
}

function qualityLabel(t: TFunction, q?: string | null) {
  const map: Record<string, string> = {
    EXCELLENT: t('Çok uygun'),
    GOOD: t('Uygun'),
    FAIR: t('Orta'),
    FAR: t('Uzak'),
  };
  return map[q ?? ''] ?? q ?? '';
}

function initials(name: string) {
  return name.split(' ').map((p) => p[0]).join('').slice(0, 2).toUpperCase();
}

function stopDistanceLabel(t: TFunction, m?: number | null) {
  if (!m || m < 50) return t('Rota üzeri');
  return metersLabel(m);
}

// ── ortak küçük bileşenler ─────────────────────────────────────────────────

function MapBackdrop({ mapSlot }: { mapSlot?: ReactNode }) {
  return (
    <div className="absolute inset-0" style={{ zIndex: 0 }}>
      {mapSlot ?? <div className="h-full w-full bg-[var(--kart)]" />}
    </div>
  );
}

function SectionTitle({ children, count, tone = 'default' }: { children: ReactNode; count?: number; tone?: 'default' | 'accent' | 'sage' }) {
  const color = tone === 'accent' ? 'text-[var(--ana-metin)]' : tone === 'sage' ? 'text-[var(--ikincil)]' : 'text-[var(--altmetin)]';
  return (
    <div className="flex items-center gap-2">
      <p className={`text-[11px] font-semibold uppercase tracking-[0.16em] ${color}`}>{children}</p>
      {count !== undefined && count > 0 && (
        <span className="rounded-full bg-[var(--vurgu)] px-2 py-0.5 text-[10px] font-bold text-[var(--vurgu-yazi)]">{count}</span>
      )}
    </div>
  );
}

function SeatStepper({
  value, min = 1, max = 8, disabled, onChange,
}: { value: number; min?: number; max?: number; disabled?: boolean; onChange: (n: number) => void }) {
  const btn = 'flex h-9 w-9 items-center justify-center rounded-full border border-[var(--kenar)] bg-[var(--zemin)] text-lg font-semibold text-[var(--baslik)] disabled:opacity-35';
  return (
    <div className="flex items-center gap-3">
      <button type="button" className={btn} disabled={disabled || value <= min} onClick={() => onChange(Math.max(min, value - 1))}>−</button>
      <span className="w-6 text-center text-lg font-bold text-[var(--baslik)]">{value}</span>
      <button type="button" className={btn} disabled={disabled || value >= max} onClick={() => onChange(Math.min(max, value + 1))}>+</button>
    </div>
  );
}

/** No-show "Bekle" geri sayımı — sürücü yolcuyu beklerken 60 sn'lik görsel sayaç. */
/** Durakta bekleme: 3 dk (sunucu da 3 dk kontrol eder; özellik: no-show). Bitince onDone. */
function WaitCountdown({ onDone }: { onDone?: () => void }) {
  const t = useT();
  const [secs, setSecs] = useState(180);
  const doneRef = useRef(onDone);
  doneRef.current = onDone;
  const firedRef = useRef(false);
  useEffect(() => {
    if (secs === 0 && !firedRef.current) {
      firedRef.current = true; // yalnızca bir kez
      doneRef.current?.();
    }
  }, [secs]);
  useEffect(() => {
    const t = setInterval(() => setSecs((p) => Math.max(0, p - 1)), 1000);
    return () => clearInterval(t);
  }, []);
  const m = Math.floor(secs / 60);
  const s = secs % 60;
  return (
    <span className="rounded-full bg-[var(--ana)]/12 px-2.5 py-0.5 text-[11px] font-semibold text-[var(--ana-metin)]">
      {t('Bekleniyor')} {m}:{String(s).padStart(2, '0')}
    </span>
  );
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
                        {candidate.recommended ? t('Önerilen rota') : t('Alternatif {n}', { n: index })}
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

// ── Durum 3: Aktif Sürüş ─────────────────────────────────────────────────────

interface ActiveTripProps {
  mapSlot?: ReactNode;
  route: RouteOfferResponse;
  approvedRequests: RideRequestResponse[];
  pendingRequest: RideRequestResponse | null;
  pendingCount?: number;
  intents: DriverPassengerIntent[];
  rewardPoints: number;
  seatCount: number;
  endingTrip: boolean;
  statusLoading: boolean;
  seatSaving?: boolean;
  sheetState?: SheetState;
  onSheetStateChange?: (s: SheetState) => void;
  onAccept: (id: number) => void;
  onReject: (id: number) => void;
  onCancelStop: (id: number) => void;
  onAcceptIntent: (intentId: number) => void;
  onDismissIntent: (intentId: number) => void;
  onSeatChange?: (n: number) => void;
  onNavigate: () => void;
  onEndTrip: () => void;
}

export function DriverActiveTripScreen({
  mapSlot, route, approvedRequests, pendingRequest, pendingCount, intents, rewardPoints,
  seatCount, endingTrip, statusLoading, seatSaving,
  sheetState, onSheetStateChange,
  onAccept, onReject, onCancelStop, onAcceptIntent, onDismissIntent, onSeatChange,
  onNavigate, onEndTrip,
}: ActiveTripProps) {
  const t = useT();
  const [passedStopIds, setPassedStopIds] = useState<Set<number>>(new Set());
  const [waitingStopId, setWaitingStopId] = useState<number | null>(null);
  const [waitDoneIds, setWaitDoneIds] = useState<Set<number>>(new Set());

  const filledSeats = approvedRequests.length;
  const isFull = filledSeats >= seatCount;
  const effectivePending = isFull ? null : pendingRequest;
  const activeStops = approvedRequests.filter((r) => !passedStopIds.has(r.id));
  const nextStop = activeStops[0] ?? null;
  const nextStopNo = nextStop ? approvedRequests.findIndex((r) => r.id === nextStop.id) + 1 : 0;
  const extraPending = Math.max(0, (pendingCount ?? (effectivePending ? 1 : 0)) - 1);

  return (
    <div className={PHONE} style={{ zIndex: 10, background: 'var(--zemin)' }}>
      <MapBackdrop mapSlot={mapSlot} />

      {/* Üst durum çubuğu */}
      <div className="absolute left-0 right-0 top-0 z-30 px-3 pt-11">
        <div className="flex items-center gap-2 rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)]/92 px-3 py-2 shadow-sm backdrop-blur">
          <span className="h-2 w-2 shrink-0 animate-pulse rounded-full bg-[var(--ikincil)]" />
          <div className="min-w-0">
            <p className="text-[11px] font-semibold uppercase tracking-wider text-[var(--ikincil)]">{t('Canlı sürüş')}</p>
            <p className="truncate text-xs font-semibold text-[var(--baslik)]">{route.originStopName} → {route.destinationStopName}</p>
          </div>
          <div className="ml-auto flex shrink-0 items-center gap-2">
            <span className={`rounded-full px-2.5 py-1 text-xs font-bold ${isFull ? 'bg-[var(--ana)] text-[var(--ana-yazi)]' : 'border border-[var(--kenar)] bg-[var(--zemin)] text-[var(--baslik)]'}`}>
              🪑 {filledSeats}/{seatCount}
            </span>
          </div>
        </div>
      </div>

      {/* Alt sheet — peek/half/full; içerik öncelik sırasına göre (peek en üstü gösterir) */}
      <BottomSheet state={sheetState} onStateChange={onSheetStateChange} peekHeight={232}>
        <div className="space-y-4 pb-2">
          {/* ── Bekleyen talepler (peek öncelikli) / Sıradaki durak ── */}
          {(effectivePending || intents.length > 0) ? (
            <section>
              <SectionTitle tone="accent" count={(effectivePending ? 1 : 0) + intents.length}>{t('Bekleyen talepler')}</SectionTitle>

              {effectivePending && (
                <article className="mt-2 rounded-[16px] border border-[var(--ana)]/30 bg-[var(--ana)]/6 p-3.5">
                  <div className="flex items-center gap-3">
                    <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-[linear-gradient(135deg,var(--corp-accent),var(--ikincil))] text-sm font-semibold text-white">{initials(effectivePending.passengerName)}</span>
                    <div className="min-w-0 flex-1">
                      <h3 className="text-sm font-semibold text-[var(--baslik)]">{effectivePending.passengerName}</h3>
                      <p className="text-[11px] text-[var(--altmetin)]">{t('{quality} eşleşme', { quality: qualityLabel(t, effectivePending.matchQuality) })}{extraPending > 0 ? t(' · +{extraPending} talep daha', { extraPending }) : ''}</p>
                    </div>
                    <div className="text-right">
                      <p className="inline-block rounded-full bg-[var(--vurgu)] px-2.5 py-0.5 text-base font-bold text-[var(--vurgu-yazi)]">+{rewardPoints}</p>
                      <p className="text-[10px] text-[var(--altmetin)]">{POINT_BRAND}</p>
                    </div>
                  </div>
                  <div className="mt-3 grid grid-cols-2 gap-2 text-[11px]">
                    <div className="rounded-[12px] bg-[var(--zemin)] px-3 py-2">
                      <p className="text-[var(--altmetin)]">{t('Biniş')}</p>
                      <p className="truncate font-semibold text-[var(--baslik)]">{effectivePending.originStopName}</p>
                      <p className="text-[var(--altmetin)]">{t('{meters} yürüme', { meters: metersLabel(effectivePending.pickupWalkMeters) })}</p>
                    </div>
                    <div className="rounded-[12px] bg-[var(--zemin)] px-3 py-2">
                      <p className="text-[var(--altmetin)]">{t('İniş')}</p>
                      <p className="truncate font-semibold text-[var(--baslik)]">{effectivePending.destinationStopName}</p>
                      <p className="text-[var(--altmetin)]">{t('{meters} yürüme', { meters: metersLabel(effectivePending.destinationWalkMeters) })}</p>
                    </div>
                  </div>
                  <OwnStopNote ownPickup={effectivePending.ownPickup} />
                  <div className="mt-3 grid grid-cols-2 gap-2">
                    <button type="button" disabled={statusLoading} onClick={() => onAccept(effectivePending.id)} className="rounded-[14px] bg-[var(--ana)] py-3 text-sm font-semibold text-[var(--ana-yazi)] disabled:opacity-45">{t('Kabul et')}</button>
                    <button type="button" disabled={statusLoading} onClick={() => onReject(effectivePending.id)} className="rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] py-3 text-sm font-semibold text-[var(--altmetin)] disabled:opacity-45">{t('Reddet')}</button>
                  </div>
                </article>
              )}

              {intents.map((intent) => (
                <div key={intent.intentId} className="mt-2 flex items-center justify-between gap-2 rounded-[14px] border border-[var(--vurgu)]/50 bg-[var(--vurgu)]/10 px-3 py-2.5">
                  <div className="flex min-w-0 items-center gap-2.5">
                    <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-[var(--vurgu)] text-xs font-bold text-[var(--vurgu-yazi)]">{intent.passengerName.charAt(0).toUpperCase()}</span>
                    <div className="min-w-0">
                      <p className="truncate text-sm font-semibold text-[var(--baslik)]">{intent.passengerName}</p>
                      <p className="truncate text-[11px] text-[var(--altmetin)]">{t('Rota üstünde')} · {intent.stopName} · {t('{meters} uzakta', { meters: metersLabel(intent.distanceMeters) })}</p>
                    </div>
                  </div>
                  <div className="flex shrink-0 items-center gap-2">
                    <button onClick={() => onAcceptIntent(intent.intentId)} className="rounded-full bg-[var(--vurgu)] px-3 py-1 text-[11px] font-semibold text-[var(--vurgu-yazi)]">{t('Kabul')}</button>
                    <button onClick={() => onDismissIntent(intent.intentId)} className="text-xs text-[var(--altmetin)]">✕</button>
                  </div>
                </div>
              ))}
            </section>
          ) : (
            <section>
              <SectionTitle tone="sage">{t('Sıradaki durak')}</SectionTitle>
              {nextStop ? (
                <div className="mt-2 rounded-[16px] border border-[var(--kenar)] bg-[var(--zemin)] p-3.5">
                  <div className="flex items-center gap-3">
                    <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-[var(--ana)] text-xs font-bold text-[var(--ana-yazi)]">{nextStopNo}</span>
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-semibold text-[var(--baslik)]">{nextStop.originStopName}</p>
                      <p className="text-[11px] text-[var(--altmetin)]">{nextStop.passengerName} · 🚶 {stopDistanceLabel(t, nextStop.pickupWalkMeters)} · ⏱ ~{minutesLabel(route.routeDurationSeconds)}</p>
                    </div>
                    <span className="shrink-0 text-[11px] text-[var(--altmetin)]">{t('{count} durak', { count: activeStops.length })}</span>
                  </div>
                </div>
              ) : (
                <div className="mt-2 rounded-[16px] border border-[var(--kenar)] bg-[var(--zemin)] p-4 text-center">
                  <p className="text-sm text-[var(--altmetin)]">{t('Henüz talep yok')}</p>
                  <p className="mt-0.5 text-[11px] text-[var(--altmetin)]/70">{t('Rotandan geçen yolcular burada görünecek')}</p>
                </div>
              )}
            </section>
          )}

          {/* ── Kabul edilen duraklar ── */}
          {approvedRequests.length > 0 && (
            <section>
              <SectionTitle count={activeStops.length}>{t('Kabul edilen duraklar')}</SectionTitle>
              <div className="mt-2 overflow-hidden rounded-[16px] border border-[var(--kenar)] bg-[var(--zemin)]">
                {approvedRequests.map((request, index) => {
                  const passed = passedStopIds.has(request.id);
                  const isNext = !passed && request.id === nextStop?.id;
                  return (
                    <div key={request.id} className={`flex items-center gap-3 px-3.5 py-3 ${index > 0 ? 'border-t border-[var(--kenar)]' : ''} ${passed ? 'opacity-45' : ''}`}>
                      <span className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-xs font-bold text-[var(--ana-yazi)] shadow-sm ${passed ? 'bg-[var(--altmetin)]' : isNext ? 'bg-[var(--ana)]' : 'bg-[var(--ikincil)]'}`}>
                        {passed ? '✓' : index + 1}
                      </span>
                      <div className="min-w-0 flex-1">
                        <p className={`truncate text-sm font-semibold text-[var(--baslik)] ${passed ? 'line-through' : ''}`}>{request.originStopName}{isNext ? t(' · Sıradaki') : ''}</p>
                        <p className="truncate text-[11px] text-[var(--altmetin)]">{request.passengerName} · {stopDistanceLabel(t, request.pickupWalkMeters)}</p>
                        {isNext && (
                          <div className="mt-1.5 flex flex-wrap items-center gap-2">
                            {request.boardingPinRequired && !request.passengerBoarded ? (
                              <DriverBoardingPinEntry
                                requestId={request.id}
                                onBoarded={() => { setPassedStopIds((p) => new Set(p).add(request.id)); setWaitingStopId(null); }}
                              />
                            ) : (
                              <button onClick={() => { setPassedStopIds((p) => new Set(p).add(request.id)); setWaitingStopId(null); }} className="rounded-full border border-[var(--kenar)] bg-[var(--kart)] px-2.5 py-0.5 text-[11px] font-semibold text-[var(--baslik)]">{t('Bindi')}</button>
                            )}
                            {waitingStopId === request.id ? (
                              <WaitCountdown onDone={() => setWaitDoneIds((p) => new Set(p).add(request.id))} />
                            ) : (
                              <button onClick={() => { setWaitingStopId(request.id); void api.post(`/api/routes/requests/${request.id}/wait`).catch(() => undefined); }} className="rounded-full border border-[var(--kenar)] bg-[var(--kart)] px-2.5 py-0.5 text-[11px] font-semibold text-[var(--ana-metin)]">{t('Bekle')}</button>
                            )}
                            <button
                              disabled={!waitDoneIds.has(request.id)}
                              title={waitDoneIds.has(request.id) ? undefined : t('Önce 3 dakika bekle')}
                              onClick={() => {
                                void api.post(`/api/routes/requests/${request.id}/no-show`).catch(() => undefined);
                                setPassedStopIds((p) => new Set(p).add(request.id));
                                setWaitingStopId(null);
                              }}
                              className="rounded-full border border-[var(--kenar)] bg-[var(--kart)] px-2.5 py-0.5 text-[11px] font-semibold text-[var(--altmetin)] disabled:opacity-40"
                            >
                              {t('Gelmedi · devam')}
                            </button>
                          </div>
                        )}
                      </div>
                      {!passed && (
                        <button type="button" disabled={statusLoading} onClick={() => onCancelStop(request.id)} className="shrink-0 rounded-full border border-red-200 bg-red-50 px-2.5 py-1 text-[11px] font-semibold text-red-700 disabled:opacity-45">{t('İptal')}</button>
                      )}
                    </div>
                  );
                })}
              </div>
            </section>
          )}

          {/* ── Acil durum (özellik: trip-safety) + durulmaz nokta bildirimi (stop-hazards) ── */}
          <SafetyActions />
          <ReportStopHazardButton />

          {/* ── Rota & navigasyon ── */}
          <section>
            <SectionTitle tone="sage">{t('Rota & navigasyon')}</SectionTitle>
            <div className="mt-2 grid grid-cols-3 gap-2 text-center">
              <div className="rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] p-2.5">
                <p className="text-sm font-bold text-[var(--baslik)]">{minutesLabel(route.routeDurationSeconds)}</p>
                <p className="text-[10px] text-[var(--altmetin)]">{t('Süre')}</p>
              </div>
              <div className="rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] p-2.5">
                <p className="text-sm font-bold text-[var(--baslik)]">{kmLabel(route.routeDistanceMeters)}</p>
                <p className="text-[10px] text-[var(--altmetin)]">{t('Mesafe')}</p>
              </div>
              <div className="flex flex-col items-center justify-center rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] p-1.5">
                {onSeatChange ? (
                  <SeatStepper value={seatCount} min={filledSeats || 1} disabled={seatSaving} onChange={onSeatChange} />
                ) : (
                  <p className="text-sm font-bold text-[var(--baslik)]">{seatCount}</p>
                )}
                <p className="text-[10px] text-[var(--altmetin)]">{t('Koltuk')}</p>
              </div>
            </div>

            <button type="button" onClick={onNavigate} className="mt-2.5 flex w-full items-center justify-center gap-2 rounded-[16px] bg-[var(--corp-accent)] py-3.5 text-sm font-bold text-white">
              {t("🧭 Google Maps'te yol tarifini aç")}
            </button>
            <p className="mt-1 text-center text-[10px] text-[var(--altmetin)]">{t("Rotayı duraklarla birlikte Google Maps'te açar")}</p>

            <button type="button" disabled={endingTrip} onClick={onEndTrip} className="mt-2.5 w-full rounded-[16px] border border-red-300 bg-red-50 py-3 text-sm font-semibold text-red-700 disabled:opacity-45">
              {endingTrip ? t('Bitiriliyor…') : t('Sürüşü bitir')}
            </button>
          </section>
        </div>
      </BottomSheet>
    </div>
  );
}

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
