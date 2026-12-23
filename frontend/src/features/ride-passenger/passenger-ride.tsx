import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { BottomSheet, type SheetState } from '../../components/bottom-sheet';
import { createIntent, createStopSuggestion, fetchRideRequests, updatePassengerCommuteLocations, updateRideRequestStatus } from '../../lib/api';
import { isSameCoordinate, type LatLng } from '../../lib/geo';
import { useT } from '../../lib/i18n';
import { resolveContext } from '../../lib/ride-context';
import { useAppStore } from '../../store/app-store';
import type { AppMode, RouteMatchResponse } from '../../types/api';
import { commutePayload, commutePickerLocation, type DriverCommuteDirection, type DriverCommuteTarget, passengerCommuteLocation } from '../commute';
import { useDriverLocation } from '../live-location';
import { PassengerDragMap, type PassengerPin } from '../map';
import type { OwnStopChoice } from '../own-stop/own-stop';
import { DriverCommuteLocationPicker } from '../place-picker';
import { AcceptedRide } from './accepted-ride';
import { ConfirmMatch } from './confirm-match';
import { MatchList } from './match-list';
import { MyRequests } from './my-requests';
import { SearchPanel } from './search-panel';
import { useDriverSearch } from './use-driver-search';
import { useRidePlaces } from './use-ride-places';
import { useSeatRequest } from './use-seat-request';

// Yolcu tam-ekran ekran kabuğu (sürücü ekranıyla aynı; bottom-nav 52px görünür kalır)
const PASSENGER_PHONE = 'fixed top-0 bottom-[52px] left-1/2 -translate-x-1/2 w-full max-w-[480px] overflow-hidden';

/** Etkinlik sayfasından "Bu sürücüyle git": /transport?to=lat,lng (özellik: event-rides) */
function placeInAddress(): LatLng | null {
  const to = new URLSearchParams(window.location.search).get('to');
  const [latitude, longitude] = (to ?? '').split(',').map(Number);
  return to && Number.isFinite(latitude) && Number.isFinite(longitude) ? { latitude, longitude } : null;
}

export function PassengerTransportView({ mode }: { mode: AppMode }) {
  const t = useT();
  const queryClient = useQueryClient();
  const [eventPlace] = useState(placeInAddress);
  const { startDirection, fillEmpty, pickup, destination, savedVirtualStop, movePickup, setDestination, keepStop } = useRidePlaces(eventPlace);
  // Son seçilen yön: ev/iş düzenlenince hangi pinin taşınacağını belirler (İşe: ev=biniş, Eve: ev=hedef)
  const [tripDirection, setTripDirection] = useState<DriverCommuteDirection>(startDirection);
  const [activePin, setActivePin] = useState<PassengerPin>('pickup');
  const [selectedRouteOfferId, setSelectedRouteOfferId] = useState<number | null>(null);
  const [message, setMessage] = useState<string | null>(() => (eventPlace && !pickup ? t('Önce ev ve iş konumunu ekle.') : null));

  // Yolcu ekranı (sürücü redesign'ı gibi): ev/iş kısayolu, ayarlanabilir yürüme eşiği,
  // snap onay modu, tam-ekran harita + bottom-sheet
  const profile = useAppStore((state) => state.profile);
  const homeLocation = passengerCommuteLocation(profile, 'home');
  const workLocation = passengerCommuteLocation(profile, 'work');
  const firstName = profile?.fullName?.trim().split(/\s+/)[0] ?? '';
  const [pickerTarget, setPickerTarget] = useState<DriverCommuteTarget | null>(eventPlace && !pickup ? 'home' : null);
  const [walkRadius, setWalkRadius] = useState<number>(600);
  const [confirmMatch, setConfirmMatch] = useState<RouteMatchResponse | null>(null);
  // Yolcunun kendi biniş noktası (özellik: own-stop); undefined = seçim tamamlanmadı, talep gönderilemez
  const [ownStop, setOwnStop] = useState<OwnStopChoice | undefined>(null);
  // Talep gönderildikten sonra confirmMatch temizlenir; ama haritanın rotayı çizmeye
  // devam etmesi için eşleşmenin geometrisini (routePath + snapped biniş/iniş) burada saklarız.
  // Aksi halde talep onaylanıp sürüş başlayınca yolcu ekranında rota kaybolur.
  const [requestedMatch, setRequestedMatch] = useState<RouteMatchResponse | null>(null);
  const [sheetState, setSheetState] = useState<SheetState>('peek');

  const passengerRequestsQuery = useQuery({
    queryKey: ['transport', 'ride-requests', 'passenger'],
    queryFn: () => fetchRideRequests('passenger'),
    // Sürücü kabul edince talep durumu polling ile güncellensin (canlı push yoksa bile)
    refetchInterval: 5000,
  });

  const commuteLocationMutation = useMutation({
    mutationFn: updatePassengerCommuteLocations,
    onSuccess: async (updatedProfile, variables) => {
      useAppStore.getState().setProfile(updatedProfile);
      await queryClient.invalidateQueries({ queryKey: ['profile'] });
      // Kaydedilen yeri haritaya yansıt — yöne göre DOĞRU pine: İşe giderken ev = biniş, iş = hedef;
      // Eve giderken tersi. (Eskiden "aktif pin"e taşınıyordu ve ev/iş karışıyordu; o yüzden yöne bağlı.)
      const savedHome = variables.homeLatitude != null;
      const saved = passengerCommuteLocation(updatedProfile, savedHome ? 'home' : 'work');
      if (saved) {
        const point = { latitude: saved.latitude, longitude: saved.longitude };
        const isPickup = savedHome === (tripDirection === 'toWork');
        if (isPickup) {
          movePickup(point);
        } else {
          setDestination(point);
        }
        const [home, work] = [passengerCommuteLocation(updatedProfile, 'home'), passengerCommuteLocation(updatedProfile, 'work')];
        if (tripDirection === 'toWork') fillEmpty(home, work); else fillEmpty(work, home);
        setConfirmMatch(null);
        setSelectedRouteOfferId(null);
      }
      setPickerTarget(null);
      setMessage(savedHome
        ? t('Ev kaydedildi: {addr}', { addr: updatedProfile.homeAddress ?? '' })
        : t('İş kaydedildi: {addr}', { addr: updatedProfile.workAddress ?? '' }));
    },
    onError: (err: unknown) => {
      const detail = (err as { response?: { status?: number; data?: { message?: string } } })?.response;
      const reason = detail?.data?.message ?? (err as Error)?.message ?? t('bilinmeyen hata');
      setMessage(detail?.status
        ? t('Konum kaydedilemedi ({status}): {reason}', { status: detail.status, reason })
        : t('Konum kaydedilemedi: {reason}', { reason }));
    },
  });

  const driverSearch = useDriverSearch({ onSelect: setSelectedRouteOfferId, onMessage: setMessage });
  const createRequestMutation = useSeatRequest({
    onSent: () => { setConfirmMatch(null); setSheetState('half'); },
    onAlreadySent: () => setConfirmMatch(null),
    onMessage: setMessage,
  });
  const stopSuggestionMutation = useMutation({
    mutationFn: createStopSuggestion,
    onSuccess: (stop) => {
      const stopPoint = { latitude: stop.latitude, longitude: stop.longitude };
      keepStop(stop);
      setMessage(t('Sanal durak kaydedildi. Aktif sürücüler ölçülüyor.'));
      if (destination) matchRoutesFromPickup(stopPoint, destination);
    },
    onError: () => {
      setMessage(t('Sanal durak kaydedilemedi.'));
    },
  });

  const cancelRequestMutation = useMutation({
    mutationFn: (requestId: number) => updateRideRequestStatus(requestId, 'CANCELLED'),
    onSuccess: async () => {
      // Kabul/iptal sürücünün rotasını değiştirebilir → eski eşleşmeler bayat.
      // Listeyi temizle ki yeni talep güncel rotaya göre yeniden aransın.
      setConfirmMatch(null);
      driverSearch.forget();
      setMessage(t('Talep iptal edildi. Rota değişmiş olabilir; tekrar denemek için "Sürücüleri bul"a bas.'));
      await queryClient.invalidateQueries({ queryKey: ['transport'] });
    },
    onError: () => setMessage(t('Talep iptal edilemedi. Tekrar dene.')),
  });

  const matches = driverSearch.matchesFor(pickup, destination);
  const passengerRequests = passengerRequestsQuery.data ?? [];

  const context = resolveContext(mode);

  const handlePinChange = useCallback((pin: PassengerPin, point: LatLng) => {
    setActivePin(pin);
    if (pin === 'pickup') {
      movePickup(point);
    } else {
      setDestination(point);
    }
    setSelectedRouteOfferId(null);
    setMessage(null);
  }, [movePickup, setDestination]);

  // Etkinlikten gelindiyse sürücüleri hemen ara
  useEffect(() => {
    if (!eventPlace || !new URLSearchParams(window.location.search).has('to')) return;
    window.history.replaceState(null, '', '/transport');
    if (pickup) driverSearch.search(pickup, eventPlace, context, walkRadius);
    // yalnızca açılışta bir kez
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  function askForPlace(target: DriverCommuteTarget) {
    setPickerTarget(target);
    setMessage(t('Önce ev ve iş konumunu ekle.'));
  }

  function matchRoutesFromPickup(pickupPoint: LatLng, target: LatLng) {
    setConfirmMatch(null);
    driverSearch.search(pickupPoint, target, context, walkRadius);
    // Best-effort: niyeti yayınla → o anda aktif sürüşteki yakın sürücülere
    // "yakında yolcu" push'u gider (dinamik eşleştirme). UI'yı bloklamaz.
    void createIntent({
      pickupLatitude: pickupPoint.latitude,
      pickupLongitude: pickupPoint.longitude,
      dropoffLatitude: target.latitude,
      dropoffLongitude: target.longitude,
      context,
    }).catch(() => { /* niyet best-effort; hatayı yut */ });
  }

  function handleSaveVirtualStopAndMatch() {
    if (!pickup || !destination) {
      const [from, to]: DriverCommuteTarget[] = tripDirection === 'toWork' ? ['home', 'work'] : ['work', 'home'];
      askForPlace(pickup ? to : from);
      return;
    }
    if (isSameCoordinate(pickup, destination)) {
      setMessage(t('Biniş ve hedef farklı olmalı.'));
      return;
    }

    if (savedVirtualStop && isSameCoordinate({
      latitude: savedVirtualStop.latitude,
      longitude: savedVirtualStop.longitude,
    }, pickup)) {
      matchRoutesFromPickup(pickup, destination);
      return;
    }

    stopSuggestionMutation.mutate({
      name: 'Yolcu sanal durağı',
      latitude: pickup.latitude,
      longitude: pickup.longitude,
      reason: 'PASSENGER_DRAG_DROP_STOP',
    });
  }

  function handleCreateRequest(match: RouteMatchResponse) {
    if (!pickup || !destination) return;
    createRequestMutation.mutate({
      routeOfferId: match.routeOfferId,
      requestedSeats: 1,
      originStopId: savedVirtualStop?.id,
      pickupLatitude: pickup.latitude,
      pickupLongitude: pickup.longitude,
      destinationLatitude: destination.latitude,
      destinationLongitude: destination.longitude,
      pickupName: savedVirtualStop?.name ?? 'Yolcu sanal durağı',
      destinationName: 'Hedefe yakın iniş',
      maxPickupWalkMeters: walkRadius,
      maxDestinationWalkMeters: walkRadius,
      ...(ownStop ?? {}),
    });
    setRequestedMatch(match); // geometriyi sakla → talep sonrası/sürüş sırasında harita rotayı korur
  }

  // Yön ön-ayarı: biniş + hedefi BİRLİKTE set eder (sürücüdeki gibi senkronize).
  // "İşe git" = Ev → İş, "Eve git" = İş → Ev. Tek pin oynatma yok → B noktası tutarlı.
  function handleTripPreset(direction: DriverCommuteDirection) {
    setTripDirection(direction);
    const toWork = direction === 'toWork';
    const origin = toWork ? homeLocation : workLocation;
    const dest = toWork ? workLocation : homeLocation;
    if (!origin || !dest) {
      // Eksik konum varsa onu eklet (ev yoksa ev, yoksa iş)
      askForPlace(!homeLocation ? 'home' : 'work');
      return;
    }
    movePickup({ latitude: origin.latitude, longitude: origin.longitude });
    setDestination({ latitude: dest.latitude, longitude: dest.longitude });
    setActivePin('pickup');
    setSelectedRouteOfferId(null);
    setConfirmMatch(null);
    setMessage(toWork
      ? t('İşe gidiş: biniş ve hedef ayarlandı. "Sürücüleri bul"a bas.')
      : t('Eve gidiş: biniş ve hedef ayarlandı. "Sürücüleri bul"a bas.'));
  }

  const bestMatch = useMemo(
    () => matches.find((match) => match.requestable) ?? matches[0] ?? null,
    [matches],
  );

  // Sürücünün canlı konumu yalnızca bu yolcunun o yolculukta canlı (bekleyen/onaylı) talebi
  // varken dinlenir; hangi yolculuk olduğunu sunucu söyler (activeTripId). Sunucu da
  // aboneliği aynı kurala göre yetkilendirir.
  const trackedTripId = passengerRequests.find(
    (r) => r.status === 'APPROVED' && r.activeTripId,
  )?.activeTripId ?? null;
  const { driverLocation, driverOffRoute } = useDriverLocation(trackedTripId);

  const acceptedRequest = passengerRequests.find((r) => r.status === 'APPROVED' || r.status === 'IN_PROGRESS') ?? null;
  // Sadece canlı (bekleyen) talepler — iptal/ret/tamamlanan ölü kayıtlar gizli
  const otherRequests = passengerRequests.filter((r) => r.status === 'PENDING' && r.id !== acceptedRequest?.id);
  const searching = driverSearch.searching || stopSuggestionMutation.isPending;

  // Haritada rota gösterilecek eşleşme: önce "Rotayı göster" (confirmMatch), yoksa canlı bir
  // talep (kabul edilmiş ya da bekleyen) varsa onun saklanan geometrisi. Böylece talep
  // gönderildikten / sürüş başladıktan sonra da rota ekranda kalır. Talep bitince/iptal olunca
  // canlı talep kalmaz → rota gizlenir (arama moduna döner).
  const liveRequest = acceptedRequest ?? otherRequests[0] ?? null;
  const routeForMap = confirmMatch
    ?? (liveRequest && requestedMatch && requestedMatch.routeOfferId === liveRequest.routeOfferId
      ? requestedMatch
      : null);

  return (
    <>
      {/* Konum seçici overlay (ev/iş kaydı) — her zaman üstte */}
      {pickerTarget && (
        <DriverCommuteLocationPicker
          target={pickerTarget}
          initialLocation={commutePickerLocation(profile, pickerTarget)}
          saving={commuteLocationMutation.isPending}
          error={commuteLocationMutation.isError ? message : null}
          onCancel={() => { setPickerTarget(null); commuteLocationMutation.reset(); }}
          onSave={(location) => commuteLocationMutation.mutate(commutePayload(pickerTarget, location))}
        />
      )}

      <div className={PASSENGER_PHONE} style={{ zIndex: 10, background: 'var(--zemin)' }}>
        {/* Tam-ekran harita arka planı */}
        <div className="absolute inset-0" style={{ zIndex: 0 }}>
          <PassengerDragMap
            pickup={pickup}
            destination={destination}
            activePin={activePin}
            match={routeForMap}
            driverLocation={driverLocation}
            showRoute={Boolean(routeForMap)}
            onChange={handlePinChange}
          />
        </div>

        {/* Üst başlık */}
        <div className="absolute left-0 right-0 top-0 z-30 bg-gradient-to-b from-[var(--kart)] to-transparent px-4 pb-6 pt-11">
          <h1 className="text-lg font-bold text-[var(--baslik)]">{t('Ulaşım')}</h1>
          <p className="text-xs text-[var(--altmetin)]">{t('Yolcu · sanal durak')}</p>
        </div>

        {/* Alt sheet */}
        <BottomSheet state={sheetState} onStateChange={setSheetState} peekHeight={300}>
          <div className="space-y-4 pb-2">
            {acceptedRequest && (
              <AcceptedRide
                request={acceptedRequest}
                offRoute={driverOffRoute}
                cancelling={cancelRequestMutation.isPending}
                onCancel={(id) => cancelRequestMutation.mutate(id)}
                cancelFailed={cancelRequestMutation.isError}
              />
            )}

            {!acceptedRequest && confirmMatch && pickup && (
              <ConfirmMatch
                match={confirmMatch}
                pickup={pickup}
                message={message}
                sending={createRequestMutation.isPending}
                canSend={!createRequestMutation.isPending && ownStop !== undefined}
                onOwnStop={setOwnStop}
                onConfirm={() => handleCreateRequest(confirmMatch)}
                onBack={() => setConfirmMatch(null)}
              />
            )}

            {!acceptedRequest && !confirmMatch && (
              <SearchPanel
                firstName={firstName}
                walkRadius={walkRadius}
                searching={searching}
                message={message}
                onDirection={handleTripPreset}
                onEditPlace={setPickerTarget}
                onWalkRadius={setWalkRadius}
                onSearch={handleSaveVirtualStopAndMatch}
              />
            )}

            {!acceptedRequest && !confirmMatch && matches.length > 0 && (
              <MatchList
                matches={matches}
                requests={otherRequests}
                selectedId={selectedRouteOfferId ?? bestMatch?.routeOfferId}
                onSelect={setSelectedRouteOfferId}
                onShow={(match) => { setSelectedRouteOfferId(match.routeOfferId); setConfirmMatch(match); setSheetState('half'); }}
              />
            )}

            <MyRequests
              requests={otherRequests}
              hasAccepted={Boolean(acceptedRequest)}
              cancelling={cancelRequestMutation.isPending}
              onCancel={(id) => cancelRequestMutation.mutate(id)}
            />
          </div>
        </BottomSheet>
      </div>
    </>
  );
}
