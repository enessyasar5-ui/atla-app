import { type ReactNode, useEffect, useRef, useState } from 'react';
import { BottomSheet, type SheetState } from '../../components/bottom-sheet';
import { api } from '../../lib/api';
import { useT } from '../../lib/i18n';
import { POINT_BRAND } from '../../lib/points';
import { type DriverPassengerIntent, type RideRequestResponse, type RouteOfferResponse } from '../../types/api';
import { DriverBoardingPinEntry } from '../boarding-pin/boarding-pin';
import { OwnStopNote } from '../own-stop/own-stop';
import { ReportStopHazardButton } from '../stop-hazards/stop-hazards';
import { SafetyActions } from '../trip-safety/trip-safety';
import { initials, kmLabel, metersLabel, minutesLabel, qualityLabel, stopDistanceLabel } from './labels';
import { MapBackdrop, PHONE, SeatStepper, SectionTitle } from './parts';

/** No-show "Bekle" geri sayımı — sürücü yolcuyu beklerken 60 sn'lik görsel sayaç. */
/** Durakta bekleme: 3 dk (sunucu da 3 dk kontrol eder; özellik: no-show). Bitince onDone. */
function WaitCountdown({ onDone }: { onDone?: () => void }) {
  const t = useT();
  const [secs, setSecs] = useState(180);
  const doneRef = useRef(onDone);
  useEffect(() => { doneRef.current = onDone; }, [onDone]);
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
