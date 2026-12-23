import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { type SheetState } from '../components/bottom-sheet';
import { commutePayload, commutePickerLocation, defaultCommutePickerCenter, type DriverCommuteDirection, type DriverCommuteTarget, passengerCommuteLocation } from '../features/commute';
import { useNearbyPassengers, useTripPublisher } from '../features/live-location';
import { DriverLiveMap, type DriverLiveMapMarker, googleMapsRouteUrl } from '../features/map';
import { DriverCommuteLocationPicker } from '../features/place-picker';
import { PassengerTransportView } from '../features/ride-passenger';
import { RatingPrompt } from '../features/trip-rating/trip-rating';
import {
  acceptIntent,
  createRoute,
  endRouteTrip,
  fetchDriverProfile,
  fetchMyRoutes,
  fetchRideRequests,
  fetchRouteCandidates,
  startRouteTrip,
  updatePassengerCommuteLocations,
  updateRideRequestStatus,
  updateRouteSeats
} from '../lib/api';
import { BRAND } from '../lib/brand';
import { isSameCoordinate, type LatLng } from '../lib/geo';
import { useT } from '../lib/i18n';
import { resolveContext } from '../lib/ride-context';
import { metersLabel } from '../lib/ride-labels';

import { useAppStore } from '../store/app-store';

import type {
  AppMode,
  RouteCandidatePayload,
  RouteCandidateResponse,
  RouteOfferCreatePayload,
  RouteOfferResponse
} from '../types/api';

import {
  DriverActiveTripScreen,
  DriverIdleScreen,
  DriverRouteSelectionScreen,
  TripSummaryScreen,
} from './transport/driver-screen';
type DriverPanelState = 'request' | 'stops' | 'trip';

const defaultDriverRouteDraft = {
  origin: { latitude: 38.6076, longitude: 27.0703 },
  destination: { latitude: 38.4714, longitude: 27.2167 },
};

function localDateTimeValue(minutesFromNow = 5) {
  const date = new Date(Date.now() + minutesFromNow * 60_000);
  date.setSeconds(0, 0);
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000);
  return local.toISOString().slice(0, 19);
}

function openExternalUrl(url: string) {
  window.open(url, '_blank', 'noopener,noreferrer');
}

function DriverTransportView({ mode }: { mode: AppMode }) {
  const t = useT();
  const queryClient = useQueryClient();
  const profile = useAppStore((state) => state.profile);
  const [selectedRouteId, setSelectedRouteId] = useState<number | null>(null);
  // Not: sürücü tarafında bu iki state yazılıyor ama ekranda gösterilmiyor (bkz. docs/roadmap.md).
  const [, setDriverState] = useState<DriverPanelState>('request');
  const [, setMessage] = useState<string | null>(null);
  const [routeDraft, setRouteDraft] = useState(defaultDriverRouteDraft);
  const [routeCandidates, setRouteCandidates] = useState<RouteCandidateResponse[]>([]);
  const [selectedCandidateKey, setSelectedCandidateKey] = useState<string | null>(null);
  const [selectedCommuteDirection, setSelectedCommuteDirection] = useState<DriverCommuteDirection>('toWork');
  const [pickerTarget, setPickerTarget] = useState<DriverCommuteTarget | null>(null);
  const knownPendingRequestIdsRef = useRef<Set<number> | null>(null);
  const [tripSummary, setTripSummary] = useState<{ passengers: number; points: number; km: number } | null>(null);
  const [tripSeats, setTripSeats] = useState<number | null>(null);
  const [sheetState, setSheetState] = useState<SheetState>('peek');

  const routesQuery = useQuery({
    queryKey: ['transport', 'driver-routes'],
    queryFn: fetchMyRoutes,
    refetchOnWindowFocus: true,
    refetchInterval: 10_000,
  });
  const requestsQuery = useQuery({
    queryKey: ['transport', 'ride-requests', 'driver'],
    queryFn: () => fetchRideRequests('driver'),
    refetchOnWindowFocus: true,
    refetchInterval: 4_000,
  });
  const driverProfileQuery = useQuery({
    queryKey: ['drivers', 'me'],
    queryFn: fetchDriverProfile,
  });

  const routes = routesQuery.data ?? [];
  const driverProfile = driverProfileQuery.data ?? null;
  const driverId = driverProfile?.id ?? null;
  // Ev/iş TEK kaynaktan: yolcu profili (/api/me). Sürücü "Eve/İşe Git" kısayolları
  // da bu kayıtlı veriyi kullanır → ayrı sürücü adresi tutulmaz, tek yerden yönetilir.
  const homeLocation = passengerCommuteLocation(profile, 'home');
  const workLocation = passengerCommuteLocation(profile, 'work');
  const commuteReady = Boolean(homeLocation && workLocation);
  const activeRoute = routes.find((route) => route.activeForPassengers);
  const selectedRoute = routes.find((route) => route.id === selectedRouteId)
    ?? activeRoute
    ?? routes[0]
    ?? null;
  const hasActiveTrip = Boolean(selectedRoute?.activeForPassengers);
  const allRequests = requestsQuery.data ?? [];
  const selectedRouteRequests = useMemo(
    () => (selectedRoute
      ? allRequests.filter((request) => request.routeOfferId === selectedRoute.id)
      : []),
    [allRequests, selectedRoute?.id],
  );
  const pendingRequests = useMemo(
    () => selectedRouteRequests.filter((request) => request.status === 'PENDING'),
    [selectedRouteRequests],
  );
  const approvedRequests = useMemo(
    () => selectedRouteRequests.filter((request) => request.status === 'APPROVED'),
    [selectedRouteRequests],
  );
  const focusedPendingRequest = pendingRequests[0] ?? null;
  const rewardPoints = selectedRoute?.rewardPointsPerPassenger
    ?? profile?.driverRewardPointsPerPassenger
    ?? 0;
  const effectiveSeats = tripSeats ?? driverProfile?.seatCount ?? selectedRoute?.availableSeats ?? 4;
  const selectedCandidate = routeCandidates.find((candidate) => candidate.candidateKey === selectedCandidateKey)
    ?? routeCandidates[0]
    ?? null;

  useEffect(() => {
    if (!selectedRoute) {
      return;
    }
    setRouteDraft({
      origin: {
        latitude: selectedRoute.originLatitude,
        longitude: selectedRoute.originLongitude,
      },
      destination: {
        latitude: selectedRoute.destinationLatitude,
        longitude: selectedRoute.destinationLongitude,
      },
    });
  }, [selectedRoute?.id]);

  useEffect(() => {
    setRouteCandidates([]);
    setSelectedCandidateKey(null);
  }, [
    routeDraft.origin.latitude,
    routeDraft.origin.longitude,
    routeDraft.destination.latitude,
    routeDraft.destination.longitude,
  ]);

  useEffect(() => {
    function refreshDriverTransport() {
      if (document.visibilityState === 'visible') {
        void queryClient.invalidateQueries({ queryKey: ['transport', 'ride-requests', 'driver'] });
        void queryClient.invalidateQueries({ queryKey: ['transport', 'driver-routes'] });
      }
    }

    document.addEventListener('visibilitychange', refreshDriverTransport);
    window.addEventListener('focus', refreshDriverTransport);
    return () => {
      document.removeEventListener('visibilitychange', refreshDriverTransport);
      window.removeEventListener('focus', refreshDriverTransport);
    };
  }, [queryClient]);

  useEffect(() => {
    const currentPendingIds = new Set(pendingRequests.map((request) => request.id));
    if (knownPendingRequestIdsRef.current === null) {
      knownPendingRequestIdsRef.current = currentPendingIds;
      return;
    }

    const newRequest = pendingRequests.find((request) => !knownPendingRequestIdsRef.current?.has(request.id));
    knownPendingRequestIdsRef.current = currentPendingIds;

    if (!newRequest) {
      return;
    }

    const notificationTitle = t('Yeni yolcu talebi');
    const notificationBody = t('{passenger} - {meters} binise', { passenger: newRequest.passengerName, meters: metersLabel(newRequest.pickupWalkMeters) });
    if (typeof window !== 'undefined'
      && 'Notification' in window
      && Notification.permission === 'granted') {
      new Notification(notificationTitle, {
        body: notificationBody,
        tag: `ride-request-${newRequest.id}`,
      });
    }

    setDriverState('request');
    setSheetState('half'); // yeni talep → alt sheet'i yarıya aç
    setMessage(`${notificationTitle}: ${notificationBody}.`);
  }, [pendingRequests]);

  const openSheet = useCallback(() => setSheetState('half'), []); // yakında yolcu → alt sheet'i yarıya aç
  const { intents, removeIntent } = useNearbyPassengers(driverId, hasActiveTrip, openSheet);
  const publishPosition = useTripPublisher(selectedRoute?.activeTripId ?? undefined);

  const routeCandidatesMutation = useMutation({
    mutationFn: fetchRouteCandidates,
    onSuccess: (candidates) => {
      setRouteCandidates(candidates);
      // Varsayılan: Google'ın önerdiği rota (Google Maps'teki gibi)
      setSelectedCandidateKey((candidates.find((c) => c.recommended) ?? candidates[0])?.candidateKey ?? null);
      setMessage(candidates.length > 0
        ? t('Sanal durak sayisina gore rota sec.')
        : t('Bu kalkis ve varis icin rota bulunamadi.'));
    },
  });

  const commuteLocationMutation = useMutation({
    // Tek kaynak: yolcu profili (/api/me). Sürücü tarafı da aynı kaydı günceller.
    mutationFn: updatePassengerCommuteLocations,
    onSuccess: async (updatedProfile) => {
      useAppStore.getState().setProfile(updatedProfile);
      setPickerTarget(null);
      setMessage(t('Ev/is konumu kaydedildi.'));
      await queryClient.invalidateQueries({ queryKey: ['profile'] });
    },
    onError: () => {
      setMessage(t('Konum kaydedilemedi.'));
    },
  });

  const createRouteMutation = useMutation({
    mutationFn: createRoute,
    onSuccess: async (route) => {
      setSelectedRouteId(route.id);
      setDriverState('trip');
      setRouteCandidates([]);
      setSelectedCandidateKey(null);
      try {
        await startRouteTrip(route.id);
        setMessage(t('Surus baslatildi.'));
      } catch {
        setMessage(t('Rota kaydedildi. Aktif surus varsa once bitir.'));
      }
      await queryClient.invalidateQueries({ queryKey: ['transport'] });
    },
    onError: (error: unknown) => {
      const maybeError = error as { response?: { status?: number } };
      setMessage(maybeError.response?.status === 409
        ? t('Rotalar eskidi. Rotalari yenile.')
        : t('Rota kaydedilemedi.'));
    },
  });

  const endMutation = useMutation({
    mutationFn: endRouteTrip,
    onSuccess: async () => {
      const passengers = approvedRequests.length;
      const points = passengers * rewardPoints;
      const km = Math.round((selectedRoute?.routeDistanceMeters ?? 0) / 100) / 10;
      setTripSummary({ passengers, points, km });
      await queryClient.invalidateQueries({ queryKey: ['transport'] });
    },
  });
  const statusMutation = useMutation({
    mutationFn: ({ requestId, status }: { requestId: number; status: string }) =>
      updateRideRequestStatus(requestId, status),
    onSuccess: async (_data, variables) => {
      setMessage(variables.status === 'APPROVED'
        ? t('Talep onaylandi.')
        : variables.status === 'CANCELLED'
          ? t('Durak iptal edildi.')
          : t('Talep guncellendi.'));
      if (variables.status === 'APPROVED') {
        setDriverState('stops');
      }
      await queryClient.invalidateQueries({ queryKey: ['transport'] });
    },
    onError: (err: unknown, variables) => {
      const detail = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      const fiil = variables.status === 'APPROVED' ? t('onaylanamadı') : variables.status === 'REJECTED' ? t('reddedilemedi') : t('güncellenemedi');
      setMessage(detail ? t('Talep {verb}: {detail}', { verb: fiil, detail }) : t('Talep {verb}.', { verb: fiil }));
    },
  });
  const seatsMutation = useMutation({
    mutationFn: ({ routeOfferId, availableSeats }: { routeOfferId: number; availableSeats: number }) =>
      updateRouteSeats(routeOfferId, availableSeats),
    onMutate: async ({ routeOfferId, availableSeats }) => {
      await queryClient.cancelQueries({ queryKey: ['transport', 'driver-routes'] });
      const prev = queryClient.getQueryData<RouteOfferResponse[]>(['transport', 'driver-routes']);
      queryClient.setQueryData<RouteOfferResponse[]>(['transport', 'driver-routes'], (old) =>
        old?.map((r) => (r.id === routeOfferId ? { ...r, availableSeats } : r)));
      return { prev };
    },
    onError: (_err, _vars, ctx) => {
      if (ctx?.prev) queryClient.setQueryData(['transport', 'driver-routes'], ctx.prev);
    },
    onSettled: async () => {
      await queryClient.invalidateQueries({ queryKey: ['transport', 'driver-routes'] });
    },
  });
  const acceptIntentMutation = useMutation({
    mutationFn: acceptIntent,
    onSuccess: async (_data, intentId) => {
      removeIntent(intentId);
      setMessage(t('Yolcu kabul edildi, rotaya eklendi.'));
      await queryClient.invalidateQueries({ queryKey: ['transport'] });
    },
    onError: () => setMessage(t('Yolcu eklenemedi (rota uygun değil veya zaten ekli).')),
  });

  function handleGoogleOpen() {
    if (!selectedRoute) {
      return;
    }

    void queryClient.invalidateQueries({ queryKey: ['transport', 'ride-requests', 'driver'] });
    openExternalUrl(googleMapsRouteUrl(selectedRoute, approvedRequests));
  }

  function commuteEndpoints(direction: DriverCommuteDirection) {
    if (!homeLocation || !workLocation) {
      return null;
    }

    const toWork = direction === 'toWork';
    return {
      origin: toWork ? homeLocation : workLocation,
      destination: toWork ? workLocation : homeLocation,
      originName: toWork ? 'Ev' : 'Is',
      destinationName: toWork ? 'Is' : 'Ev',
      note: toWork ? 'Ise gidis' : 'Eve donus',
    };
  }

  function buildCandidatePayload(direction: DriverCommuteDirection): RouteCandidatePayload | null {
    const endpoints = commuteEndpoints(direction);
    if (!endpoints || isSameCoordinate(endpoints.origin, endpoints.destination)) {
      return null;
    }

    return {
      context: resolveContext(mode),
      originLatitude: endpoints.origin.latitude,
      originLongitude: endpoints.origin.longitude,
      originName: endpoints.originName,
      destinationLatitude: endpoints.destination.latitude,
      destinationLongitude: endpoints.destination.longitude,
      destinationName: endpoints.destinationName,
      availableSeats: effectiveSeats,
      companyOnly: mode === 'corporate',
    };
  }

  function handleLoadCandidates(direction: DriverCommuteDirection) {
    const endpoints = commuteEndpoints(direction);
    const payload = buildCandidatePayload(direction);
    if (!endpoints || !payload) {
      setMessage(t('Once ev ve is konumunu kaydet.'));
      return;
    }

    setSelectedCommuteDirection(direction);
    setRouteDraft({
      origin: endpoints.origin,
      destination: endpoints.destination,
    });
    setDriverState('trip');
    routeCandidatesMutation.mutate(payload);
  }

  function handleSaveRoute(candidateOverride?: RouteCandidateResponse) {
    const candidate = candidateOverride ?? selectedCandidate;
    const endpoints = commuteEndpoints(selectedCommuteDirection);
    const candidatePayload = buildCandidatePayload(selectedCommuteDirection);

    if (!endpoints || !candidatePayload) {
      setMessage(t('Once ev ve is konumunu kaydet.'));
      return;
    }

    if (!candidate) {
      setMessage(t('Once rota sec.'));
      return;
    }

    const payload: RouteOfferCreatePayload = {
      ...candidatePayload,
      departureTime: localDateTimeValue(),
      availableSeats: effectiveSeats,
      companyOnly: mode === 'corporate',
      notes: endpoints.note,
      selectedCandidateKey: candidate.candidateKey,
    };
    createRouteMutation.mutate(payload);
  }

  // ── UI state derivation ──────────────────────────────────────────────────
  const showRouteSelection = !hasActiveTrip &&
    (routeCandidates.length > 0 || routeCandidatesMutation.isPending);

  const homeWorkMarkers = useMemo<DriverLiveMapMarker[]>(() => {
    const arr: DriverLiveMapMarker[] = [];
    if (homeLocation) arr.push({ id: t('Ev'), point: { latitude: homeLocation.latitude, longitude: homeLocation.longitude }, color: BRAND.amber, label: 'E' });
    if (workLocation) arr.push({ id: t('İş'), point: { latitude: workLocation.latitude, longitude: workLocation.longitude }, color: BRAND.murekkep, label: 'İ' });
    return arr;
  }, [homeLocation?.latitude, homeLocation?.longitude, workLocation?.latitude, workLocation?.longitude]);

  const idleCenter = useMemo<LatLng>(() => {
    if (homeLocation && workLocation) {
      return {
        latitude: (homeLocation.latitude + workLocation.latitude) / 2,
        longitude: (homeLocation.longitude + workLocation.longitude) / 2,
      };
    }
    if (homeLocation) return { latitude: homeLocation.latitude, longitude: homeLocation.longitude };
    if (workLocation) return { latitude: workLocation.latitude, longitude: workLocation.longitude };
    return defaultCommutePickerCenter;
  }, [homeLocation?.latitude, homeLocation?.longitude, workLocation?.latitude, workLocation?.longitude]);

  const pendingPickupPoint = useMemo<LatLng | null>(() => (
    focusedPendingRequest
      ? { latitude: focusedPendingRequest.originLatitude, longitude: focusedPendingRequest.originLongitude }
      : null
  ), [focusedPendingRequest?.id]);

  return (
    <>
      {/* Konum seçici overlay — her zaman üstte */}
      {pickerTarget && (
        <DriverCommuteLocationPicker
          target={pickerTarget}
          initialLocation={commutePickerLocation(profile, pickerTarget)}
          saving={commuteLocationMutation.isPending}
          onCancel={() => setPickerTarget(null)}
          onSave={(location) => commuteLocationMutation.mutate(commutePayload(pickerTarget, location))}
        />
      )}

      {/* Sürüş özeti */}
      {!pickerTarget && tripSummary && (
        <TripSummaryScreen
          passengers={tripSummary.passengers}
          points={tripSummary.points}
          km={tripSummary.km}
          onDone={() => setTripSummary(null)}
        />
      )}

      {/* Durum 3: Aktif sürüş */}
      {!pickerTarget && !tripSummary && hasActiveTrip && selectedRoute && (
        <DriverActiveTripScreen
          mapSlot={(
            <DriverLiveMap
              route={selectedRoute}
              requests={approvedRequests}
              pendingPickup={pendingPickupPoint}
              intents={intents}
              liveLocation
              onPosition={publishPosition}
            />
          )}
          route={selectedRoute}
          approvedRequests={approvedRequests}
          pendingRequest={focusedPendingRequest}
          pendingCount={pendingRequests.length}
          intents={intents}
          rewardPoints={rewardPoints}
          seatCount={selectedRoute.availableSeats ?? effectiveSeats}
          endingTrip={endMutation.isPending}
          statusLoading={statusMutation.isPending}
          seatSaving={seatsMutation.isPending}
          sheetState={sheetState}
          onSheetStateChange={setSheetState}
          onAccept={(id) => { statusMutation.mutate({ requestId: id, status: 'APPROVED' }); setSheetState('peek'); }}
          onReject={(id) => { statusMutation.mutate({ requestId: id, status: 'REJECTED' }); setSheetState('peek'); }}
          onCancelStop={(id) => statusMutation.mutate({ requestId: id, status: 'CANCELLED' })}
          onAcceptIntent={(intentId) => acceptIntentMutation.mutate(intentId)}
          onDismissIntent={(intentId) => removeIntent(intentId)}
          onSeatChange={(n) => { if (selectedRoute) seatsMutation.mutate({ routeOfferId: selectedRoute.id, availableSeats: n }); }}
          onNavigate={handleGoogleOpen}
          onEndTrip={() => selectedRoute && endMutation.mutate(selectedRoute.id)}
        />
      )}

      {/* Durum 2: Rota seçimi */}
      {!pickerTarget && !tripSummary && !hasActiveTrip && showRouteSelection && (
        <DriverRouteSelectionScreen
          mapSlot={(
            <DriverLiveMap
              candidate={selectedCandidate ?? undefined}
              alternatives={routeCandidates.filter((c) => c.candidateKey !== selectedCandidate?.candidateKey)}
              onSelectCandidate={setSelectedCandidateKey}
              fallbackCenter={routeDraft.origin}
            />
          )}
          candidates={routeCandidates}
          selectedKey={selectedCandidateKey}
          direction={selectedCommuteDirection}
          rewardPoints={rewardPoints}
          seatCount={effectiveSeats}
          loading={routeCandidatesMutation.isPending}
          saving={createRouteMutation.isPending}
          onSelect={(candidate) => setSelectedCandidateKey(candidate.candidateKey)}
          onSeatChange={(n) => setTripSeats(n)}
          onConfirm={() => handleSaveRoute()}
          onBack={() => {
            setRouteCandidates([]);
            setSelectedCandidateKey(null);
          }}
        />
      )}

      {/* Durum 1: Boşta */}
      {!pickerTarget && !tripSummary && !hasActiveTrip && !showRouteSelection && (
        <DriverIdleScreen
          mapSlot={(
            <DriverLiveMap
              markers={homeWorkMarkers}
              fallbackCenter={idleCenter}
              liveLocation
            />
          )}
          homeLocation={homeLocation}
          workLocation={workLocation}
          commuteReady={commuteReady}
          totalPoints={profile?.driverRewardPointBalance ?? 0}
          candidatesLoading={routeCandidatesMutation.isPending}
          selectedDirection={selectedCommuteDirection}
          onGoToWork={() => handleLoadCandidates('toWork')}
          onGoHome={() => handleLoadCandidates('toHome')}
          onEditLocation={(t) => setPickerTarget(t)}
        />
      )}
    </>
  );
}

export function TransportPage() {
  const mode = useAppStore((state) => state.mode);
  const profile = useAppStore((state) => state.profile);
  const isApprovedDriver = profile?.driverStatus === 'APPROVED';

  return (
    <>
      {/* Puanlanmamış son yolculuk varsa üstte kart (özellik: trip-rating) */}
      <div className="relative z-20 mb-3 empty:hidden"><RatingPrompt /></div>
      {isApprovedDriver ? <DriverTransportView mode={mode} /> : <PassengerTransportView mode={mode} />}
    </>
  );
}
