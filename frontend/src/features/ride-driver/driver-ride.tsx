import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useCallback, useMemo, useState } from 'react';
import type { SheetState } from '../../components/bottom-sheet';
import { acceptIntent, updatePassengerCommuteLocations } from '../../lib/api';
import { BRAND } from '../../lib/brand';
import type { LatLng } from '../../lib/geo';
import { useT } from '../../lib/i18n';
import { useAppStore } from '../../store/app-store';
import type { AppMode } from '../../types/api';
import { commutePayload, commutePickerLocation, defaultCommutePickerCenter, type DriverCommuteTarget, passengerCommuteLocation } from '../commute';
import { useNearbyPassengers, useTripPublisher } from '../live-location';
import { DriverLiveMap, type DriverLiveMapMarker, googleMapsRouteUrl } from '../map';
import { DriverCommuteLocationPicker } from '../place-picker';
import { DriverActiveTripScreen } from './active-trip-screen';
import { DriverMessage } from './driver-message';
import { DriverIdleScreen } from './idle-screen';
import { DriverRouteSelectionScreen } from './route-choice-screen';
import { TripSummaryScreen } from './summary-screen';
import { useDriverTrip } from './use-driver-trip';
import { useRouteChoice } from './use-route-choice';

function openExternalUrl(url: string) {
  window.open(url, '_blank', 'noopener,noreferrer');
}

export function DriverTransportView({ mode }: { mode: AppMode }) {
  const t = useT();
  const queryClient = useQueryClient();
  const profile = useAppStore((state) => state.profile);
  const [message, setMessage] = useState<string | null>(null);
  const clearMessage = useCallback(() => setMessage(null), []);
  const [pickerTarget, setPickerTarget] = useState<DriverCommuteTarget | null>(null);
  const [sheetState, setSheetState] = useState<SheetState>('peek');

  const openSheet = useCallback(() => setSheetState('half'), []); // yeni talep ya da yakında yolcu → alt sheet'i yarıya aç
  const {
    driverProfile, driverId, selectedRoute, hasActiveTrip, approvedRequests, pendingRequests, focusedPendingRequest, rewardPoints,
    selectRoute, tripSummary, closeSummary, endMutation, statusMutation, seatsMutation,
  } = useDriverTrip({ onNewRequest: openSheet, onMessage: setMessage });
  // Ev/iş TEK kaynaktan: yolcu profili (/api/me). Sürücü "Eve/İşe Git" kısayolları
  // da bu kayıtlı veriyi kullanır → ayrı sürücü adresi tutulmaz, tek yerden yönetilir.
  const homeLocation = passengerCommuteLocation(profile, 'home');
  const workLocation = passengerCommuteLocation(profile, 'work');
  const commuteReady = Boolean(homeLocation && workLocation);
  const choice = useRouteChoice({ mode, homeLocation, workLocation, selectedRoute, driverProfile, onCreated: selectRoute, onMessage: setMessage });

  const { intents, removeIntent } = useNearbyPassengers(driverId, hasActiveTrip, openSheet);
  const publishPosition = useTripPublisher(selectedRoute?.activeTripId ?? undefined);

  const commuteLocationMutation = useMutation({
    // Tek kaynak: yolcu profili (/api/me). Sürücü tarafı da aynı kaydı günceller.
    mutationFn: updatePassengerCommuteLocations,
    onSuccess: async (updatedProfile) => {
      useAppStore.getState().setProfile(updatedProfile);
      setPickerTarget(null);
      setMessage(t('Ev/iş konumu kaydedildi.'));
      await queryClient.invalidateQueries({ queryKey: ['profile'] });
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

  const showRouteSelection = !hasActiveTrip &&
    (choice.routeCandidates.length > 0 || choice.loading);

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
          error={commuteLocationMutation.isError ? t('Konum kaydedilemedi.') : null}
          onCancel={() => { setPickerTarget(null); commuteLocationMutation.reset(); }}
          onSave={(location) => commuteLocationMutation.mutate(commutePayload(pickerTarget, location))}
        />
      )}

      {!pickerTarget && message && <DriverMessage text={message} onGone={clearMessage} />}

      {/* Sürüş özeti */}
      {!pickerTarget && tripSummary && (
        <TripSummaryScreen
          passengers={tripSummary.passengers}
          points={tripSummary.points}
          km={tripSummary.km}
          onDone={() => closeSummary()}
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
          seatCount={selectedRoute.availableSeats ?? choice.effectiveSeats}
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
              candidate={choice.selectedCandidate ?? undefined}
              alternatives={choice.routeCandidates.filter((c) => c.candidateKey !== choice.selectedCandidate?.candidateKey)}
              onSelectCandidate={choice.setSelectedCandidateKey}
              fallbackCenter={choice.routeDraft.origin}
            />
          )}
          candidates={choice.routeCandidates}
          selectedKey={choice.selectedCandidateKey}
          direction={choice.selectedCommuteDirection}
          rewardPoints={rewardPoints}
          seatCount={choice.effectiveSeats}
          loading={choice.loading}
          saving={choice.saving}
          onSelect={(candidate) => choice.setSelectedCandidateKey(candidate.candidateKey)}
          onSeatChange={(n) => choice.setTripSeats(n)}
          onConfirm={() => choice.handleSaveRoute()}
          onBack={choice.closeChoice}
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
          candidatesLoading={choice.loading}
          selectedDirection={choice.selectedCommuteDirection}
          onGoToWork={() => choice.handleLoadCandidates('toWork')}
          onGoHome={() => choice.handleLoadCandidates('toHome')}
          onEditLocation={(t) => setPickerTarget(t)}
        />
      )}
    </>
  );
}
