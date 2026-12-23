import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { createRoute, fetchRouteCandidates, startRouteTrip } from '../../lib/api';
import { isSameCoordinate } from '../../lib/geo';
import { useT } from '../../lib/i18n';
import { resolveContext } from '../../lib/ride-context';
import type { AppMode, DriverProfileResponse, RouteCandidatePayload, RouteCandidateResponse, RouteOfferCreatePayload, RouteOfferResponse } from '../../types/api';
import type { DriverCommuteDirection, DriverCommuteLocation } from '../commute';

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

/** Yol seçimi: iki yön için aday yolları getirir, seçileni kaydeder ve sürüşü başlatır. */
export function useRouteChoice({ mode, homeLocation, workLocation, selectedRoute, driverProfile, onCreated, onMessage }: {
  mode: AppMode;
  homeLocation: DriverCommuteLocation | null;
  workLocation: DriverCommuteLocation | null;
  selectedRoute: RouteOfferResponse | null;
  driverProfile: DriverProfileResponse | null;
  onCreated: (routeId: number) => void;
  onMessage: (message: string) => void;
}) {
  const t = useT();
  const queryClient = useQueryClient();
  const [routeDraft, setRouteDraft] = useState(defaultDriverRouteDraft);
  const [routeCandidates, setRouteCandidates] = useState<RouteCandidateResponse[]>([]);
  const [selectedCandidateKey, setSelectedCandidateKey] = useState<string | null>(null);
  const [selectedCommuteDirection, setSelectedCommuteDirection] = useState<DriverCommuteDirection>('toWork');
  const [tripSeats, setTripSeats] = useState<number | null>(null);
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

  const routeCandidatesMutation = useMutation({
    mutationFn: fetchRouteCandidates,
    onSuccess: (candidates) => {
      setRouteCandidates(candidates);
      // Varsayılan: Google'ın önerdiği rota (Google Maps'teki gibi)
      setSelectedCandidateKey((candidates.find((c) => c.recommended) ?? candidates[0])?.candidateKey ?? null);
      if (candidates.length === 0) onMessage(t('Bu kalkış ve varış için rota bulunamadı.'));
    },
    onError: () => onMessage(t('Rotalar alınamadı. Tekrar dene.')),
  });

  const createRouteMutation = useMutation({
    mutationFn: createRoute,
    onSuccess: async (route) => {
      onCreated(route.id);
      setRouteCandidates([]);
      setSelectedCandidateKey(null);
      try {
        await startRouteTrip(route.id);
        onMessage(t('Sürüş başlatıldı.'));
      } catch {
        onMessage(t('Rota kaydedildi. Aktif sürüş varsa önce bitir.'));
      }
      await queryClient.invalidateQueries({ queryKey: ['transport'] });
    },
    onError: (error: unknown) => {
      const maybeError = error as { response?: { status?: number } };
      onMessage(maybeError.response?.status === 409
        ? t('Rotalar eskidi. Rotaları yenile.')
        : t('Rota kaydedilemedi.'));
    },
  });

  function commuteEndpoints(direction: DriverCommuteDirection) {
    if (!homeLocation || !workLocation) {
      return null;
    }

    const toWork = direction === 'toWork';
    return {
      origin: toWork ? homeLocation : workLocation,
      destination: toWork ? workLocation : homeLocation,
      originName: toWork ? 'Ev' : 'İş',
      destinationName: toWork ? 'İş' : 'Ev',
      note: toWork ? 'İşe gidiş' : 'Eve dönüş',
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
      onMessage(t('Önce ev ve iş konumunu kaydet.'));
      return;
    }

    setSelectedCommuteDirection(direction);
    setRouteDraft({
      origin: endpoints.origin,
      destination: endpoints.destination,
    });
    routeCandidatesMutation.mutate(payload);
  }

  function handleSaveRoute(candidateOverride?: RouteCandidateResponse) {
    const candidate = candidateOverride ?? selectedCandidate;
    const endpoints = commuteEndpoints(selectedCommuteDirection);
    const candidatePayload = buildCandidatePayload(selectedCommuteDirection);

    if (!endpoints || !candidatePayload) {
      onMessage(t('Önce ev ve iş konumunu kaydet.'));
      return;
    }

    if (!candidate) {
      onMessage(t('Önce rota seç.'));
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

  function closeChoice() {
    setRouteCandidates([]);
    setSelectedCandidateKey(null);
  }

  return {
    routeDraft, routeCandidates, selectedCandidateKey, selectedCandidate, selectedCommuteDirection, effectiveSeats,
    loading: routeCandidatesMutation.isPending,
    saving: createRouteMutation.isPending,
    setSelectedCandidateKey, setTripSeats, handleLoadCandidates, handleSaveRoute, closeChoice,
  };
}
