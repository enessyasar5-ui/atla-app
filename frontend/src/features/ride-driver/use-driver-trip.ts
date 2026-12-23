import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useMemo, useRef, useState } from 'react';
import { endRouteTrip, fetchDriverProfile, fetchMyRoutes, fetchRideRequests, updateRideRequestStatus, updateRouteSeats } from '../../lib/api';
import { useT } from '../../lib/i18n';
import { metersLabel } from '../../lib/ride-labels';
import { useAppStore } from '../../store/app-store';
import type { RideRequestResponse, RouteOfferResponse } from '../../types/api';

const NO_REQUESTS: RideRequestResponse[] = [];

/** Sürücünün rotası ve yolcu talepleri: sunucudan okur, talebi yanıtlar, koltuğu değiştirir, sürüşü bitirir. */
export function useDriverTrip({ onNewRequest, onMessage }: {
  /** İkisi de her çizimde değişmemeli (useCallback) */
  onNewRequest: () => void;
  onMessage: (message: string) => void;
}) {
  const t = useT();
  const queryClient = useQueryClient();
  const profile = useAppStore((state) => state.profile);
  const [selectedRouteId, setSelectedRouteId] = useState<number | null>(null);
  const knownPendingRequestIdsRef = useRef<Set<number> | null>(null);
  const [tripSummary, setTripSummary] = useState<{ passengers: number; points: number; km: number } | null>(null);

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
  const activeRoute = routes.find((route) => route.activeForPassengers);
  const selectedRoute = routes.find((route) => route.id === selectedRouteId)
    ?? activeRoute
    ?? routes[0]
    ?? null;
  const hasActiveTrip = Boolean(selectedRoute?.activeForPassengers);
  const allRequests = requestsQuery.data ?? NO_REQUESTS;
  const routeId = selectedRoute?.id;
  const selectedRouteRequests = useMemo(
    () => allRequests.filter((request) => request.routeOfferId === routeId),
    [allRequests, routeId],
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
    const notificationBody = t('{passenger} - {meters} binişe', { passenger: newRequest.passengerName, meters: metersLabel(newRequest.pickupWalkMeters) });
    if (typeof window !== 'undefined'
      && 'Notification' in window
      && Notification.permission === 'granted') {
      new Notification(notificationTitle, {
        body: notificationBody,
        tag: `ride-request-${newRequest.id}`,
      });
    }

    onNewRequest();
    onMessage(`${notificationTitle}: ${notificationBody}.`);
  }, [pendingRequests, onNewRequest, onMessage, t]);

  const endMutation = useMutation({
    mutationFn: endRouteTrip,
    onSuccess: async () => {
      const passengers = approvedRequests.length;
      const points = passengers * rewardPoints;
      const km = Math.round((selectedRoute?.routeDistanceMeters ?? 0) / 100) / 10;
      setTripSummary({ passengers, points, km });
      await queryClient.invalidateQueries({ queryKey: ['transport'] });
    },
    onError: () => onMessage(t('Sürüş bitirilemedi. Tekrar dene.')),
  });
  const statusMutation = useMutation({
    mutationFn: ({ requestId, status }: { requestId: number; status: string }) =>
      updateRideRequestStatus(requestId, status),
    onSuccess: async (_data, variables) => {
      onMessage(variables.status === 'APPROVED'
        ? t('Talep onaylandı.')
        : variables.status === 'CANCELLED'
          ? t('Durak iptal edildi.')
          : t('Talep güncellendi.'));
      await queryClient.invalidateQueries({ queryKey: ['transport'] });
    },
    onError: (err: unknown, variables) => {
      const detail = (err as { response?: { data?: { message?: string } } })?.response?.data?.message;
      const fiil = variables.status === 'APPROVED' ? t('onaylanamadı') : variables.status === 'REJECTED' ? t('reddedilemedi') : t('güncellenemedi');
      onMessage(detail ? t('Talep {verb}: {detail}', { verb: fiil, detail }) : t('Talep {verb}.', { verb: fiil }));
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
      onMessage(t('Koltuk sayısı değiştirilemedi.'));
    },
    onSettled: async () => {
      await queryClient.invalidateQueries({ queryKey: ['transport', 'driver-routes'] });
    },
  });

  return {
    driverProfile, driverId, selectedRoute, hasActiveTrip, approvedRequests, pendingRequests, focusedPendingRequest, rewardPoints,
    selectRoute: setSelectedRouteId,
    tripSummary, closeSummary: () => setTripSummary(null),
    endMutation, statusMutation, seatsMutation,
  };
}
