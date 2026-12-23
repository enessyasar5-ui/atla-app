import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { BottomSheet, type SheetState } from '../components/bottom-sheet';
import { PassengerBoardingPin } from '../features/boarding-pin/boarding-pin';
import { DriverLiveMap, type DriverLiveMapMarker, googleMapsRouteUrl, googlePoint, loadGoogleMapsScript, PassengerDragMap, type PassengerPin } from '../features/map';
import { type OwnStopChoice, OwnStopPicker } from '../features/own-stop/own-stop';
import { RatingPrompt } from '../features/trip-rating/trip-rating';
import { SafetyActions } from '../features/trip-safety/trip-safety';
import {
  acceptIntent,
  confirmBoarding,
  createIntent,
  createRideRequest,
  createRoute,
  createStopSuggestion,
  endRouteTrip,
  fetchDriverProfile,
  fetchMyRoutes,
  fetchPlace,
  fetchRideRequests,
  fetchRouteCandidates,
  matchRoutes,
  reverseGeocode,
  searchPlaces,
  startRouteTrip,
  updatePassengerCommuteLocations,
  updateRideRequestStatus,
  updateRouteSeats,
} from '../lib/api';
import { BRAND } from '../lib/brand';
import { isSameCoordinate, type LatLng } from '../lib/geo';
import { t, useT } from '../lib/i18n';
import { cssColorFor, metersLabel, minutesLabel, qualityLabel, rejectionLabel, stopPointLabel } from '../lib/ride-labels';
import { getStompClient } from '../lib/websocket';
import { useAppStore } from '../store/app-store';
import type {
  DriverPassengerIntent, AppMode,
  DriverCommuteLocationPayload, PlaceSuggestion, ProfileResponse,
  RideRequestResponse,
  RouteCandidatePayload,
  RouteCandidateResponse,
  RouteMatchResponse,
  RouteOfferCreatePayload,
  RouteOfferResponse,
  VirtualStopResponse
} from '../types/api';


import {
  DriverActiveTripScreen,
  DriverIdleScreen,
  DriverRouteSelectionScreen,
  TripSummaryScreen,
} from './transport/driver-screen';
type DriverPanelState = 'request' | 'stops' | 'trip';
type DriverCommuteTarget = 'home' | 'work';
type DriverCommuteDirection = 'toWork' | 'toHome';

type DriverCommuteLocation = LatLng & {
  address: string;
  placeId?: string;
};

const savedPassengerStops = [
  {
    id: 'home',
    label: 'Ev',
    detail: 'Bayrakli Ust Gecit',
    point: { latitude: 38.464172, longitude: 27.162386 },
  },
  {
    id: 'work',
    label: 'Is',
    detail: 'Bornova, Turkcell Merkez',
    point: { latitude: 38.449085, longitude: 27.204824 },
  },
  {
    id: 'favorite',
    label: 'Favori durak',
    detail: 'Alaybey aktarma noktasi',
    point: { latitude: 38.4596, longitude: 27.1082 },
  },
];

const defaultDriverRouteDraft = {
  origin: { latitude: 38.6076, longitude: 27.0703 },
  destination: { latitude: 38.4714, longitude: 27.2167 },
};

const defaultCommutePickerCenter = { latitude: 38.4612, longitude: 27.1618 };

/** Yolcu profilinden ev/iş kısayolu konumu (sürücü commute'unun ProfileResponse karşılığı). */
function passengerCommuteLocation(profile: ProfileResponse | undefined | null, target: DriverCommuteTarget): DriverCommuteLocation | null {
  if (!profile) {
    return null;
  }

  const address = target === 'home' ? profile.homeAddress : profile.workAddress;
  const placeId = target === 'home' ? profile.homePlaceId : profile.workPlaceId;
  const snappedLatitude = target === 'home' ? profile.homeSnappedLatitude : profile.workSnappedLatitude;
  const snappedLongitude = target === 'home' ? profile.homeSnappedLongitude : profile.workSnappedLongitude;
  const latitude = snappedLatitude ?? (target === 'home' ? profile.homeLatitude : profile.workLatitude);
  const longitude = snappedLongitude ?? (target === 'home' ? profile.homeLongitude : profile.workLongitude);

  // == null → hem undefined hem JSON null'ı yakalar (backend ayarsız alanı null döndürür)
  if (latitude == null || longitude == null) {
    return null;
  }

  return {
    latitude,
    longitude,
    address: address ?? (target === 'home' ? t('Ev') : t('Is')),
    placeId,
  };
}

/**
 * Konum seçicide gösterilecek nokta: kullanıcının KENDİ seçtiği ham koordinat.
 * (Eskiden yola oturtulmuş nokta gösteriliyordu → seçici her açılışta pini biraz kaydırıyor,
 * "Kaydet"e basınca kayık nokta tekrar kaydedilip her seferinde biraz daha kayıyordu.)
 */
function commutePickerLocation(profile: ProfileResponse | undefined | null, target: DriverCommuteTarget): DriverCommuteLocation | null {
  if (!profile) return null;
  const latitude = target === 'home' ? profile.homeLatitude : profile.workLatitude;
  const longitude = target === 'home' ? profile.homeLongitude : profile.workLongitude;
  if (latitude == null || longitude == null) return null;
  return {
    latitude,
    longitude,
    address: (target === 'home' ? profile.homeAddress : profile.workAddress) ?? (target === 'home' ? t('Ev') : t('Is')),
    placeId: (target === 'home' ? profile.homePlaceId : profile.workPlaceId) ?? undefined,
  };
}

/** Google Places oturum anahtarı (rastgele UUID) */
function newPlacesSessionToken() {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

// Yolcu tam-ekran ekran kabuğu (sürücü ekranıyla aynı; bottom-nav 52px görünür kalır)
const PASSENGER_PHONE = 'fixed top-0 bottom-[52px] left-1/2 -translate-x-1/2 w-full max-w-[480px] overflow-hidden';

// Ayarlanabilir yürüme-mesafesi eşiği seçenekleri (sanal durak yarıçapı yumuşatma)
const PASSENGER_WALK_OPTIONS = [
  { meters: 300, label: '300m' },
  { meters: 600, label: '600m' },
  { meters: 1000, label: '1km' },
] as const;

function resolveContext(mode: AppMode) {
  return mode === 'corporate' ? 'COMPANY' : 'INDIVIDUAL';
}

function localDateTimeValue(minutesFromNow = 5) {
  const date = new Date(Date.now() + minutesFromNow * 60_000);
  date.setSeconds(0, 0);
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000);
  return local.toISOString().slice(0, 19);
}

function canCancelRideRequest(request: RideRequestResponse) {
  return request.status === 'PENDING' || request.status === 'APPROVED';
}

function openExternalUrl(url: string) {
  window.open(url, '_blank', 'noopener,noreferrer');
}

function DriverCommuteLocationPicker({
  target,
  initialLocation,
  onCancel,
  onSave,
  saving,
}: {
  target: DriverCommuteTarget;
  initialLocation: DriverCommuteLocation | null;
  onCancel: () => void;
  onSave: (location: DriverCommuteLocation) => void;
  saving: boolean;
}) {
  const t = useT();
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<any>(null);
  const markerRef = useRef<any>(null);
  const fallbackAddress = target === 'home' ? t('Ev konumu') : t('Is konumu');
  const [selectedLocation, setSelectedLocation] = useState<DriverCommuteLocation>(
    () => initialLocation ?? { ...defaultCommutePickerCenter, address: fallbackAddress },
  );
  const [status, setStatus] = useState(t('Adres ara ya da haritada pini sürükle.'));
  const [query, setQuery] = useState('');
  const [suggestions, setSuggestions] = useState<PlaceSuggestion[]>([]);
  // Google aynı arama oturumundaki istekleri tek oturum sayıp ucuz faturalar:
  // yazmaya başla → öneri seç arası aynı token, seçince yenilenir.
  const sessionTokenRef = useRef(newPlacesSessionToken());
  const selectedRef = useRef(selectedLocation);
  selectedRef.current = selectedLocation;

  // Pin/tıklama sonrası konum: koordinatı hemen al, adresi backend'den sonradan doldur.
  const applyPoint = useCallback((point: LatLng, pan: boolean) => {
    setSelectedLocation({ ...point, address: `${point.latitude.toFixed(5)}, ${point.longitude.toFixed(5)}` });
    markerRef.current?.setPosition(googlePoint(point));
    if (pan) mapRef.current?.panTo(googlePoint(point));
    reverseGeocode(point.latitude, point.longitude)
      .then((place) => {
        // Bu arada kullanıcı pini yine oynattıysa eski cevabı yazma
        if (isSameCoordinate(selectedRef.current, point)) {
          setSelectedLocation({ ...point, address: place.address || selectedRef.current.address, placeId: place.placeId || undefined });
        }
      })
      .catch(() => { /* adres bulunamadı: koordinat metni kalır, kayıt yine çalışır */ });
  }, []);

  // Harita YALNIZ BİR KEZ kurulur. (Eski sürüm her pin hareketinde haritayı ve arama
  // kutusunu yeniden kuruyordu → arama kutusuna üst üste dinleyici biniyor, ev/iş karışıyordu.)
  useEffect(() => {
    let cancelled = false;
    const listeners: { remove: () => void }[] = [];

    loadGoogleMapsScript()
      .then(() => {
        if (cancelled || !containerRef.current || !window.google?.maps?.Map) return;
        const g = window.google.maps;
        const start = googlePoint(selectedRef.current);
        const map = new g.Map(containerRef.current, {
          center: start,
          zoom: 15,
          disableDefaultUI: true,
          gestureHandling: 'greedy',
          clickableIcons: false,
          backgroundColor: BRAND.haritaZemin,
        });
        mapRef.current = map;
        markerRef.current = new g.Marker({
          map,
          draggable: true,
          position: start,
          title: fallbackAddress,
          icon: {
            path: g.SymbolPath.CIRCLE,
            fillColor: target === 'home' ? BRAND.amber : BRAND.ana,
            fillOpacity: 1,
            strokeColor: '#ffffff',
            strokeWeight: 3,
            scale: 13,
          },
        });
        listeners.push(map.addListener('click', (event: any) => {
          if (!event.latLng) return;
          applyPoint({ latitude: event.latLng.lat(), longitude: event.latLng.lng() }, true);
          setStatus(t('Konum seçildi. Kaydedince en yakın yola oturtulur.'));
        }));
        listeners.push(markerRef.current.addListener('dragend', (event: any) => {
          if (!event.latLng) return;
          applyPoint({ latitude: event.latLng.lat(), longitude: event.latLng.lng() }, false);
          setStatus(t('Pin taşındı. Kaydedince en yakın yola oturtulur.'));
        }));
      })
      .catch(() => setStatus(t('Google Maps yüklenemedi; adres aramasıyla seçebilirsin.')));

    return () => {
      cancelled = true;
      listeners.forEach((l) => l.remove());
      markerRef.current?.setMap(null);
      markerRef.current = null;
      mapRef.current = null;
    };
  }, [target]); // eslint-disable-line react-hooks/exhaustive-deps

  // Yazdıkça öneri getir (300 ms bekleyerek — her tuşta Google'a gitmesin)
  useEffect(() => {
    const text = query.trim();
    if (text.length < 2) {
      setSuggestions([]);
      return;
    }
    let cancelled = false;
    const timer = window.setTimeout(() => {
      searchPlaces(text, sessionTokenRef.current, selectedRef.current)
        .then((items) => {
          if (cancelled) return;
          setSuggestions(items);
          if (items.length === 0) setStatus(t('Sonuç bulunamadı. Haritadan pin seçebilirsin.'));
        })
        .catch(() => {
          if (!cancelled) setStatus(t('Adres araması şu an çalışmıyor; haritadan pin seç.'));
        });
    }, 300);
    return () => { cancelled = true; window.clearTimeout(timer); };
  }, [query, t]);

  function handlePickSuggestion(suggestion: PlaceSuggestion) {
    setSuggestions([]);
    setQuery(suggestion.primaryText);
    fetchPlace(suggestion.placeId, sessionTokenRef.current)
      .then((place) => {
        const point = { latitude: place.latitude, longitude: place.longitude };
        setSelectedLocation({ ...point, address: place.address || place.name, placeId: place.placeId });
        markerRef.current?.setPosition(googlePoint(point));
        mapRef.current?.panTo(googlePoint(point));
        mapRef.current?.setZoom(16);
        setStatus(t('Adres seçildi. Gerekirse pini ince ayar için sürükle.'));
      })
      .catch(() => setStatus(t('Adresin konumu alınamadı; haritadan pin seç.')))
      .finally(() => { sessionTokenRef.current = newPlacesSessionToken(); });
  }

  return (
    <div className="fixed inset-0 z-50 flex items-end bg-black/35 p-4 backdrop-blur-sm sm:items-center sm:justify-center">
      <div className="w-full max-w-md overflow-hidden rounded-[28px] border border-[var(--kenar)] bg-[var(--kart)] shadow-2xl">
        <div className="relative border-b border-[var(--kenar)] p-4">
          <p className="text-[11px] uppercase tracking-[0.18em] text-[var(--altmetin)]">
            {target === 'home' ? t('Ev adresi') : t('Is adresi')}
          </p>
          <h2 className="mt-1 text-lg font-semibold text-[var(--baslik)]">
            {target === 'home' ? t('Evinin konumunu seç') : t('İşinin konumunu seç')}
          </h2>
          <input
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder={t('Adres veya yer ara')}
            className="mt-3 w-full rounded-[16px] border border-[var(--kenar)] bg-white/60 px-4 py-3 text-sm outline-none"
          />
          {suggestions.length > 0 && (
            <ul className="absolute left-4 right-4 top-full z-10 -mt-2 max-h-64 overflow-y-auto rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)] shadow-xl">
              {suggestions.map((suggestion) => (
                <li key={suggestion.placeId}>
                  <button
                    type="button"
                    onClick={() => handlePickSuggestion(suggestion)}
                    className="w-full border-b border-[var(--kenar)] px-4 py-2.5 text-left last:border-b-0 hover:bg-white/50"
                  >
                    <p className="text-sm font-semibold text-[var(--baslik)]">{suggestion.primaryText}</p>
                    {suggestion.secondaryText && (
                      <p className="text-[11px] text-[var(--altmetin)]">{suggestion.secondaryText}</p>
                    )}
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
        <div ref={containerRef} className="h-[330px] w-full bg-[var(--kart)]" />
        <div className="space-y-3 p-4">
          <div className="rounded-[16px] border border-[var(--kenar)] bg-white/35 p-3">
            <p className="text-sm font-semibold text-[var(--baslik)]">{selectedLocation.address}</p>
            <p className="mt-1 text-[11px] text-[var(--altmetin)]">{status}</p>
          </div>
          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={onCancel}
              className="rounded-[16px] border border-[var(--kenar)] bg-white/35 px-4 py-3 text-sm font-semibold text-[var(--altmetin)]"
            >
              {t('Vazgec')}
            </button>
            <button
              type="button"
              disabled={saving}
              onClick={() => onSave(selectedLocation)}
              className="rounded-[16px] bg-[var(--ana)] px-4 py-3 text-sm font-semibold text-[var(--ana-yazi)] disabled:opacity-45"
            >
              {saving ? t('Kaydediliyor') : t('Kaydet')}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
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
  const [intents, setIntents] = useState<DriverPassengerIntent[]>([]);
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

  // Dinamik eşleşme — rotaya uyan yakın yolcuları WebSocket ile dinle (yalnızca aktif sürüşte)
  useEffect(() => {
    if (!driverId || !hasActiveTrip) {
      setIntents([]);
      return;
    }
    const client = getStompClient();
    let sub: { unsubscribe: () => void } | undefined;
    let cancelled = false;

    // Bağlantı gerçekten kurulmadan subscribe çağırmak @stomp/stompjs'te
    // "There is no underlying STOMP connection" fırlatır; try/catch ile sararak
    // WebSocket hatasının tüm uygulamayı çökertmesini engelliyoruz.
    const doSubscribe = () => {
      if (cancelled || sub) return;
      try {
        sub = client.subscribe(`/topic/driver/${driverId}/passenger-intents`, (frame) => {
          try {
            const intent = JSON.parse(frame.body) as DriverPassengerIntent;
            navigator.vibrate?.([40, 70, 40]);
            setSheetState('half'); // yakında yolcu → alt sheet'i yarıya aç
            setIntents((prev) => (
              prev.some((p) => p.intentId === intent.intentId)
                ? prev
                : [intent, ...prev].slice(0, 6)
            ));
          } catch {
            /* gövde parse edilemedi — yoksay */
          }
        });
      } catch {
        /* bağlantı henüz hazır değil — onConnect ile tekrar denenecek */
      }
    };

    const prevOnConnect = client.onConnect;
    client.onConnect = (frame) => {
      prevOnConnect?.(frame);
      doSubscribe();
    };

    if (client.connected) {
      doSubscribe();
    } else if (!client.active) {
      client.activate();
    }

    return () => {
      cancelled = true;
      client.onConnect = prevOnConnect ?? (() => {});
      try { sub?.unsubscribe(); } catch { /* bağlantı yoksa yoksay */ }
    };
  }, [driverId, hasActiveTrip]);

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
      setIntents((prev) => prev.filter((i) => i.intentId !== intentId));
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

  function handleSaveCommuteLocation(target: DriverCommuteTarget, location: DriverCommuteLocation) {
    const payload: DriverCommuteLocationPayload = target === 'home'
      ? {
        homeAddress: location.address,
        homePlaceId: location.placeId,
        homeLatitude: location.latitude,
        homeLongitude: location.longitude,
      }
      : {
        workAddress: location.address,
        workPlaceId: location.placeId,
        workLatitude: location.latitude,
        workLongitude: location.longitude,
      };
    commuteLocationMutation.mutate(payload);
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
          onSave={(location) => handleSaveCommuteLocation(pickerTarget, location)}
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
              publishTripId={selectedRoute.activeTripId ?? undefined}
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
          onDismissIntent={(intentId) => setIntents((prev) => prev.filter((i) => i.intentId !== intentId))}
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

function PassengerTransportView({ mode }: { mode: AppMode }) {
  const t = useT();
  const queryClient = useQueryClient();
  const [pickup, setPickup] = useState<LatLng>(() => {
    try {
      const raw = localStorage.getItem('savedVirtualStop');
      if (raw) {
        const stop = JSON.parse(raw) as VirtualStopResponse;
        if (stop.latitude && stop.longitude) {
          return { latitude: stop.latitude, longitude: stop.longitude };
        }
      }
    } catch { /* ignore */ }
    const home = passengerCommuteLocation(useAppStore.getState().profile, 'home');
    return home ? { latitude: home.latitude, longitude: home.longitude } : savedPassengerStops[0].point;
  });
  const [destination, setDestination] = useState<LatLng>(() => {
    const work = passengerCommuteLocation(useAppStore.getState().profile, 'work');
    return work ? { latitude: work.latitude, longitude: work.longitude } : savedPassengerStops[1].point;
  });
  // Son seçilen yön: ev/iş düzenlenince hangi pinin taşınacağını belirler (İşe: ev=biniş, Eve: ev=hedef)
  const [tripDirection, setTripDirection] = useState<DriverCommuteDirection>('toWork');
  const [activePin, setActivePin] = useState<PassengerPin>('pickup');
  const [selectedRouteOfferId, setSelectedRouteOfferId] = useState<number | null>(null);
  const [savedVirtualStop, setSavedVirtualStop] = useState<VirtualStopResponse | null>(() => {
    try {
      const raw = localStorage.getItem('savedVirtualStop');
      return raw ? (JSON.parse(raw) as VirtualStopResponse) : null;
    } catch {
      return null;
    }
  });
  const [matchedPickup, setMatchedPickup] = useState<LatLng | null>(null);
  const [matchedDestination, setMatchedDestination] = useState<LatLng | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  // Yolcu ekranı (sürücü redesign'ı gibi): ev/iş kısayolu, ayarlanabilir yürüme eşiği,
  // snap onay modu, tam-ekran harita + bottom-sheet
  const profile = useAppStore((state) => state.profile);
  const homeLocation = passengerCommuteLocation(profile, 'home');
  const workLocation = passengerCommuteLocation(profile, 'work');
  const firstName = profile?.fullName?.trim().split(/\s+/)[0] ?? '';
  const [pickerTarget, setPickerTarget] = useState<DriverCommuteTarget | null>(null);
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
          setPickup(point);
          setSavedVirtualStop(null);
          try { localStorage.removeItem('savedVirtualStop'); } catch { /* yoksay */ }
        } else {
          setDestination(point);
        }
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

  const matchMutation = useMutation({
    mutationFn: matchRoutes,
    onSuccess: (matches) => {
      const firstRequestable = matches.find((match) => match.requestable);
      setSelectedRouteOfferId(firstRequestable?.routeOfferId ?? matches[0]?.routeOfferId ?? null);
      setMessage(matches.length > 0
        ? t('Aktif suruculer olculdu. Her kartta binise ve hedefe kalan mesafe gorunur.')
        : t('Bu hedef icin aktif surucu bulunamadi.'));
    },
    // Eskiden hata sessizdi: bağlantı koptuğunda liste boş kalıyor, yolcu "sürücü yok" sanıyordu.
    onError: (err: unknown) => {
      const status = (err as { response?: { status?: number } })?.response?.status;
      setMessage(status
        ? t('Sürücüler aranamadı (hata {status}). Tekrar dene.', { status })
        : t('Sunucuya ulaşılamadı. İnternet bağlantını kontrol edip tekrar dene.'));
    },
  });

  const createRequestMutation = useMutation({
    mutationFn: createRideRequest,
    onSuccess: async () => {
      setConfirmMatch(null);
      setSheetState('half');
      setMessage(t('Talep gönderildi. Sürücü onayını bekliyor.'));
      await queryClient.invalidateQueries({ queryKey: ['transport', 'ride-requests'] });
      await queryClient.invalidateQueries({ queryKey: ['transport', 'driver-routes'] });
    },
    onError: (err: unknown) => {
      const resp = (err as { response?: { status?: number; data?: unknown } })?.response;
      const data = resp?.data;
      const detail = typeof data === 'string' ? data : (data as { message?: string })?.message;
      const reason = detail ?? (err as Error)?.message ?? t('bilinmeyen hata');
      if ((data as { code?: string } | undefined)?.code === 'SUBSCRIPTION_REQUIRED') {
        setMessage(t('Yolculuk istemek için aktif aboneliğin olmalı.'));
        return;
      }
      if (detail?.includes('already have an active ride request')) {
        setConfirmMatch(null);
        setMessage(t('Bu sürücüye zaten talep gönderdin; onayını bekliyorsun. "Taleplerim" bölümünden takip edebilir ya da iptal edebilirsin.'));
        void queryClient.invalidateQueries({ queryKey: ['transport', 'ride-requests'] });
        return;
      }
      setMessage(resp?.status
        ? t('Talep gönderilemedi ({status}): {reason}', { status: resp.status, reason })
        : t('Talep gönderilemedi: {reason}', { reason }));
    },
  });
  const stopSuggestionMutation = useMutation({
    mutationFn: createStopSuggestion,
    onSuccess: (stop) => {
      const stopPoint = { latitude: stop.latitude, longitude: stop.longitude };
      setSavedVirtualStop(stop);
      localStorage.setItem('savedVirtualStop', JSON.stringify(stop));
      setPickup(stopPoint);
      setMessage(t('Sanal durak kaydedildi. Aktif suruculer olculuyor.'));
      matchRoutesFromPickup(stopPoint);
    },
    onError: () => {
      setMessage(t('Sanal durak kaydedilemedi.'));
    },
  });
  const boardingMutation = useMutation({
    mutationFn: (requestId: number) => confirmBoarding(requestId),
    onSuccess: async () => {
      setMessage(t('Biniş onaylandı. İyi yolculuklar!'));
      await queryClient.invalidateQueries({ queryKey: ['transport'] });
    },
    onError: () => setMessage(t('Biniş onaylanamadı. Yolculuk başlamış olmalı.')),
  });

  const cancelRequestMutation = useMutation({
    mutationFn: (requestId: number) => updateRideRequestStatus(requestId, 'CANCELLED'),
    onSuccess: async () => {
      // Kabul/iptal sürücünün rotasını değiştirebilir → eski eşleşmeler bayat.
      // Listeyi temizle ki yeni talep güncel rotaya göre yeniden aransın.
      setConfirmMatch(null);
      setMatchedPickup(null);
      setMatchedDestination(null);
      setMessage(t('Talep iptal edildi. Rota değişmiş olabilir; tekrar denemek için "Sürücüleri bul"a bas.'));
      await queryClient.invalidateQueries({ queryKey: ['transport'] });
    },
  });

  const matchesAreFresh = Boolean(matchedPickup && matchedDestination
    && isSameCoordinate(matchedPickup, pickup)
    && isSameCoordinate(matchedDestination, destination));
  const matches = matchesAreFresh ? matchMutation.data ?? [] : [];
  const passengerRequests = passengerRequestsQuery.data ?? [];

  const context = resolveContext(mode);

  const handlePinChange = useCallback((pin: PassengerPin, point: LatLng) => {
    setActivePin(pin);
    if (pin === 'pickup') {
      setPickup(point);
      setSavedVirtualStop(null);
      localStorage.removeItem('savedVirtualStop');
    } else {
      setDestination(point);
    }
    setSelectedRouteOfferId(null);
    setMessage(null);
  }, []);

  // Etkinlik sayfasından "Bu sürücüyle git": /transport?to=lat,lng → hedefi ayarla ve sürücüleri ara (özellik: event-rides)
  useEffect(() => {
    const to = new URLSearchParams(window.location.search).get('to');
    if (!to) return;
    const [lat, lng] = to.split(',').map(Number);
    window.history.replaceState(null, '', '/transport');
    if (!Number.isFinite(lat) || !Number.isFinite(lng)) return;
    const target: LatLng = { latitude: lat, longitude: lng };
    setDestination(target);
    setMatchedPickup(pickup);
    setMatchedDestination(target);
    setConfirmMatch(null);
    matchMutation.mutate({
      context,
      pickupLatitude: pickup.latitude,
      pickupLongitude: pickup.longitude,
      destinationLatitude: lat,
      destinationLongitude: lng,
      requestedSeats: 1,
      maxPickupWalkMeters: walkRadius,
      maxDestinationWalkMeters: walkRadius,
    });
    // yalnızca açılışta bir kez
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  function matchRoutesFromPickup(pickupPoint: LatLng) {
    setMatchedPickup(pickupPoint);
    setMatchedDestination(destination);
    setConfirmMatch(null);
    matchMutation.mutate({
      context,
      pickupLatitude: pickupPoint.latitude,
      pickupLongitude: pickupPoint.longitude,
      destinationLatitude: destination.latitude,
      destinationLongitude: destination.longitude,
      requestedSeats: 1,
      maxPickupWalkMeters: walkRadius,
      maxDestinationWalkMeters: walkRadius,
    });
    // Best-effort: niyeti yayınla → o anda aktif sürüşteki yakın sürücülere
    // "yakında yolcu" push'u gider (dinamik eşleştirme). UI'yı bloklamaz.
    void createIntent({
      pickupLatitude: pickupPoint.latitude,
      pickupLongitude: pickupPoint.longitude,
      dropoffLatitude: destination.latitude,
      dropoffLongitude: destination.longitude,
      context,
    }).catch(() => { /* niyet best-effort; hatayı yut */ });
  }

  function handleSaveVirtualStopAndMatch() {
    if (isSameCoordinate(pickup, destination)) {
      setMessage(t('Binis ve hedef farkli olmali.'));
      return;
    }

    if (savedVirtualStop && isSameCoordinate({
      latitude: savedVirtualStop.latitude,
      longitude: savedVirtualStop.longitude,
    }, pickup)) {
      matchRoutesFromPickup(pickup);
      return;
    }

    stopSuggestionMutation.mutate({
      name: 'Yolcu sanal duragi',
      latitude: pickup.latitude,
      longitude: pickup.longitude,
      reason: 'PASSENGER_DRAG_DROP_STOP',
    });
  }

  function handleCreateRequest(match: RouteMatchResponse) {
    createRequestMutation.mutate({
      routeOfferId: match.routeOfferId,
      requestedSeats: 1,
      originStopId: savedVirtualStop?.id,
      pickupLatitude: pickup.latitude,
      pickupLongitude: pickup.longitude,
      destinationLatitude: destination.latitude,
      destinationLongitude: destination.longitude,
      pickupName: savedVirtualStop?.name ?? 'Yolcu sanal duragi',
      destinationName: 'Hedefe yakin inis',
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
      setPickerTarget(!homeLocation ? 'home' : 'work');
      setMessage(t('Önce ev ve iş konumunu ekle.'));
      return;
    }
    setPickup({ latitude: origin.latitude, longitude: origin.longitude });
    setSavedVirtualStop(null);
    localStorage.removeItem('savedVirtualStop');
    setDestination({ latitude: dest.latitude, longitude: dest.longitude });
    setActivePin('pickup');
    setSelectedRouteOfferId(null);
    setConfirmMatch(null);
    setMessage(toWork
      ? t('İşe gidiş: biniş ve hedef ayarlandı. "Sürücüleri bul"a bas.')
      : t('Eve gidiş: biniş ve hedef ayarlandı. "Sürücüleri bul"a bas.'));
  }

  function handleSaveCommuteLocation(target: DriverCommuteTarget, location: DriverCommuteLocation) {
    const payload: DriverCommuteLocationPayload = target === 'home'
      ? { homeAddress: location.address, homePlaceId: location.placeId, homeLatitude: location.latitude, homeLongitude: location.longitude }
      : { workAddress: location.address, workPlaceId: location.placeId, workLatitude: location.latitude, workLongitude: location.longitude };
    commuteLocationMutation.mutate(payload);
  }

  const bestMatch = useMemo(
    () => matches.find((match) => match.requestable) ?? matches[0] ?? null,
    [matches],
  );

  // Sürücünün canlı konumu yalnızca bu yolcunun o yolculukta canlı (bekleyen/onaylı) talebi
  // varken dinlenir; hangi yolculuk olduğunu sunucu söyler (activeTripId). Sunucu da
  // aboneliği aynı kurala göre yetkilendirir.
  const [driverLocation, setDriverLocation] = useState<LatLng | null>(null);
  const [driverOffRoute, setDriverOffRoute] = useState(false);
  const trackedTripId = passengerRequests.find(
    (r) => r.status === 'APPROVED' && r.activeTripId,
  )?.activeTripId ?? null;
  useEffect(() => {
    if (!trackedTripId) { setDriverLocation(null); setDriverOffRoute(false); return; }
    const client = getStompClient();
    let sub: { unsubscribe: () => void } | undefined;
    let cancelled = false;
    const doSub = () => {
      if (cancelled || sub) return;
      try {
        sub = client.subscribe(`/topic/trip/${trackedTripId}/location`, (frame) => {
          try {
            const loc = JSON.parse(frame.body) as { latitude: number; longitude: number; offRoute?: boolean };
            setDriverLocation({ latitude: loc.latitude, longitude: loc.longitude });
            setDriverOffRoute(loc.offRoute === true);
          } catch { /* gövde parse edilemedi */ }
        });
      } catch { /* henüz bağlı değil — onConnect ile denenecek */ }
    };
    const prevOnConnect = client.onConnect;
    client.onConnect = (f) => { prevOnConnect?.(f); doSub(); };
    if (client.connected) doSub(); else if (!client.active) client.activate();
    return () => {
      cancelled = true;
      client.onConnect = prevOnConnect ?? (() => {});
      try { sub?.unsubscribe(); } catch { /* yoksay */ }
    };
  }, [trackedTripId]);

  const acceptedRequest = passengerRequests.find((r) => r.status === 'APPROVED' || r.status === 'IN_PROGRESS') ?? null;
  // Sadece canlı (bekleyen) talepler — iptal/ret/tamamlanan ölü kayıtlar gizli
  const otherRequests = passengerRequests.filter((r) => r.status === 'PENDING' && r.id !== acceptedRequest?.id);
  const searching = matchMutation.isPending || stopSuggestionMutation.isPending;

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
          onCancel={() => setPickerTarget(null)}
          onSave={(location) => handleSaveCommuteLocation(pickerTarget, location)}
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
            fullScreen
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
            {/* ── Kabul edilen talep (sadeleştirilmiş): biniş/iniş + araç ── */}
            {acceptedRequest && (
              <section className="rounded-[18px] border border-[var(--ikincil)]/40 bg-[var(--ikincil)]/8 p-4">
                <div className="flex items-center gap-2">
                  <span className="h-2 w-2 animate-pulse rounded-full bg-[var(--ikincil)]" />
                  <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--ikincil)]">{t('Sürücü kabul etti')}</p>
                </div>
                <div className="mt-3 space-y-2">
                  <div className="flex items-center gap-2.5">
                    <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-[var(--ana)] text-[13px] leading-none" title={t('Biniş')}>📍</span>
                    <p className="truncate text-sm font-semibold text-[var(--baslik)]">{acceptedRequest.originStopName}</p>
                  </div>
                  <div className="flex items-center gap-2.5">
                    <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-[var(--ikincil)] text-[13px] leading-none" title={t('Hedef')}>🏁</span>
                    <p className="truncate text-sm font-semibold text-[var(--baslik)]">{acceptedRequest.destinationStopName}</p>
                  </div>
                </div>
                <div className="mt-3 flex items-center justify-between rounded-[14px] border border-[var(--kenar)] bg-[var(--kart)] px-3.5 py-3">
                  <div className="min-w-0">
                    <p className="truncate text-sm font-semibold text-[var(--baslik)]">
                      {acceptedRequest.driverVehicleBrandModel ?? acceptedRequest.driverVehicleType ?? acceptedRequest.driverName}
                    </p>
                    <p className="mt-0.5 flex items-center gap-1.5 text-[11px] text-[var(--altmetin)]">
                      {acceptedRequest.driverVehicleColor && (
                        <>
                          <span className="inline-block h-2.5 w-2.5 rounded-full border border-[var(--kenar)]" style={{ backgroundColor: cssColorFor(acceptedRequest.driverVehicleColor) }} />
                          {acceptedRequest.driverVehicleColor}
                          <span className="text-[var(--kenar)]">·</span>
                        </>
                      )}
                      {acceptedRequest.driverName}
                    </p>
                  </div>
                  {acceptedRequest.driverPlateNumber && (
                    <span className="shrink-0 rounded-[8px] border-2 border-[var(--baslik)] bg-white px-2.5 py-1 text-sm font-bold tracking-wider text-[var(--baslik)]">
                      {acceptedRequest.driverPlateNumber}
                    </span>
                  )}
                </div>
                {acceptedRequest.status === 'APPROVED' && acceptedRequest.activeTripId && (
                  acceptedRequest.passengerBoarded ? (
                    <p className="mt-2.5 rounded-[14px] border border-[var(--ikincil)]/40 bg-[var(--ikincil)]/12 py-2.5 text-center text-sm font-semibold text-[var(--ikincil)]">
                      {t('Biniş onaylandı ✓')}
                    </p>
                  ) : acceptedRequest.boardingPinRequired ? (
                    acceptedRequest.boardingPin ? <PassengerBoardingPin pin={acceptedRequest.boardingPin} /> : null
                  ) : (
                    <button
                      type="button"
                      disabled={boardingMutation.isPending}
                      onClick={() => boardingMutation.mutate(acceptedRequest.id)}
                      className="mt-2.5 w-full rounded-[14px] bg-[var(--ana)] py-3 text-sm font-bold text-[var(--ana-yazi)] disabled:opacity-45"
                    >
                      {t('Araca bindim')}
                    </button>
                  )
                )}
                {driverOffRoute && (
                  <p role="alert" className="mt-2.5 rounded-[12px] border border-[var(--vurgu)] bg-[var(--zemin)] p-3 text-xs text-[var(--baslik)]">
                    {acceptedRequest.passengerBoarded
                      ? t("Araç planlanan yoldan ayrıldı. Bir sorun varsa yolculuğunu paylaş ya da 112'yi ara.")
                      : t('Sürücün planlanan yolda değil, gecikebilir.')}
                  </p>
                )}
                {acceptedRequest.status === 'APPROVED' && <SafetyActions rideRequestId={acceptedRequest.id} />}
                {canCancelRideRequest(acceptedRequest) && (
                  <button
                    type="button"
                    disabled={cancelRequestMutation.isPending}
                    onClick={() => cancelRequestMutation.mutate(acceptedRequest.id)}
                    className="mt-2.5 w-full rounded-[14px] border border-red-200 bg-red-50 py-2.5 text-sm font-semibold text-red-700 disabled:opacity-45"
                  >
                    {t('Yolculuğu iptal et')}
                  </button>
                )}
              </section>
            )}

            {/* ── Snap onay modu: seçilen eşleşmeyi canlı haritada onayla ── */}
            {!acceptedRequest && confirmMatch && (
              <section className="rounded-[18px] border border-[var(--ana)]/40 bg-[var(--ana)]/6 p-4">
                <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--ana-metin)]">{t('Durağı onayla')}</p>
                <h3 className="mt-1 text-base font-semibold text-[var(--baslik)]">{confirmMatch.driverName}</h3>
                <p className="text-xs text-[var(--altmetin)]">{confirmMatch.routeOriginStopName} {'->'} {confirmMatch.routeDestinationStopName}</p>
                <p className="mt-2 text-xs text-[var(--altmetin)]">
                  {t('Biniş ve inişin sürücünün rotasına çekildi — haritada işaretli. Yürüme mesafelerini kontrol et.')}
                </p>
                {(stopPointLabel(confirmMatch.pickupPointType, confirmMatch.pickupPointName)
                  || stopPointLabel(confirmMatch.dropoffPointType, confirmMatch.dropoffPointName)) && (
                  <div className="mt-2 space-y-1 text-xs text-[var(--baslik)]">
                    {stopPointLabel(confirmMatch.pickupPointType, confirmMatch.pickupPointName) && (
                      <p><span className="text-[var(--altmetin)]">{t('Biniş')}: </span>{stopPointLabel(confirmMatch.pickupPointType, confirmMatch.pickupPointName)}</p>
                    )}
                    {stopPointLabel(confirmMatch.dropoffPointType, confirmMatch.dropoffPointName) && (
                      <p><span className="text-[var(--altmetin)]">{t('İniş')}: </span>{stopPointLabel(confirmMatch.dropoffPointType, confirmMatch.dropoffPointName)}</p>
                    )}
                  </div>
                )}
                {confirmMatch.pickupLatitude != null && confirmMatch.dropoffLatitude != null && (
                  <div className="mt-2 flex gap-2">
                    <button
                      type="button"
                      onClick={() => window.dispatchEvent(new CustomEvent('atla:map-focus', { detail: {
                        from: { latitude: confirmMatch.requestedPickupLatitude, longitude: confirmMatch.requestedPickupLongitude },
                        to: { latitude: confirmMatch.pickupLatitude as number, longitude: confirmMatch.pickupLongitude as number },
                      } }))}
                      className="rounded-full border border-[var(--kenar)] bg-[var(--kart)] px-3 py-1 text-[11px] font-semibold text-[var(--baslik)]"
                    >
                      {t('Biniş yerini göster')}
                    </button>
                    <button
                      type="button"
                      onClick={() => window.dispatchEvent(new CustomEvent('atla:map-focus', { detail: {
                        from: { latitude: confirmMatch.dropoffLatitude as number, longitude: confirmMatch.dropoffLongitude as number },
                        to: { latitude: confirmMatch.requestedDestinationLatitude, longitude: confirmMatch.requestedDestinationLongitude },
                      } }))}
                      className="rounded-full border border-[var(--kenar)] bg-[var(--kart)] px-3 py-1 text-[11px] font-semibold text-[var(--baslik)]"
                    >
                      {t('İniş yerini göster')}
                    </button>
                  </div>
                )}
                <div className="mt-3 grid grid-cols-3 gap-2 text-center">
                  <div className="rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] p-2">
                    <p className="text-[10px] text-[var(--altmetin)]">{confirmMatch.walkDistanceSource === 'GOOGLE_WALKING' ? t('Binişe yürüyüş') : t('Binişe')}</p>
                    <p className="text-sm font-bold text-[var(--baslik)]">{metersLabel(confirmMatch.pickupWalkMeters)}</p>
                  </div>
                  <div className="rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] p-2">
                    <p className="text-[10px] text-[var(--altmetin)]">{confirmMatch.walkDistanceSource === 'GOOGLE_WALKING' ? t('İnişten yürüyüş') : t('İnişe')}</p>
                    <p className="text-sm font-bold text-[var(--baslik)]">{metersLabel(confirmMatch.destinationWalkMeters)}</p>
                  </div>
                  <div className="rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] p-2">
                    <p className="text-[10px] text-[var(--altmetin)]">{t('Varış ~')}</p>
                    <p className="text-sm font-bold text-[var(--baslik)]">{minutesLabel(confirmMatch.routeDurationSeconds)}</p>
                  </div>
                </div>
                <OwnStopPicker
                  key={`${confirmMatch.routeOfferId}:${pickup.latitude}:${pickup.longitude}`}
                  routeOfferId={confirmMatch.routeOfferId}
                  latitude={pickup.latitude}
                  longitude={pickup.longitude}
                  onChange={setOwnStop}
                />
                <div className="mt-3 grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    disabled={createRequestMutation.isPending || ownStop === undefined}
                    onClick={() => handleCreateRequest(confirmMatch)}
                    className="rounded-[14px] bg-[var(--ana)] py-3 text-sm font-semibold text-[var(--ana-yazi)] disabled:opacity-50"
                  >
                    {createRequestMutation.isPending ? t('Gönderiliyor…') : t('Onayla ve talep gönder')}
                  </button>
                  <button
                    type="button"
                    onClick={() => setConfirmMatch(null)}
                    className="rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] py-3 text-sm font-semibold text-[var(--altmetin)]"
                  >
                    {t('Vazgeç')}
                  </button>
                </div>
                {message && (
                  <p className="mt-2 rounded-[12px] border border-[var(--ana)]/30 bg-[var(--kart)] px-3 py-2 text-xs text-[var(--ana-metin)]">{message}</p>
                )}
              </section>
            )}

            {/* ── Arama: ev/iş kısayolu + yürüme eşiği + sürücü bul ── */}
            {!acceptedRequest && !confirmMatch && (
              <section>
                <p className="mb-2 text-base font-semibold text-[var(--baslik)]">
                  {firstName ? t('Nereye gidiyorsun, {name}?', { name: firstName }) : t('Nereye gidiyorsun?')}
                </p>
                <div className="grid grid-cols-2 gap-2.5">
                  <button
                    type="button"
                    onClick={() => handleTripPreset('toWork')}
                    className="rounded-[16px] bg-[var(--ana)] py-4 text-base font-bold text-[var(--ana-yazi)] active:scale-[0.98]"
                  >
                    {t('İşe')}
                  </button>
                  <button
                    type="button"
                    onClick={() => handleTripPreset('toHome')}
                    className="rounded-[16px] bg-[var(--ikincil)] py-4 text-base font-bold text-white active:scale-[0.98]"
                  >
                    {t('Eve')}
                  </button>
                </div>
                <div className="mt-2 grid grid-cols-2 gap-2">
                  {/* Sıra üstteki butonlarla aynı: İşe → İş konumu, Eve → Ev konumu */}
                  {(['work', 'home'] as DriverCommuteTarget[]).map((target) => (
                    <button
                      key={target}
                      type="button"
                      onClick={() => setPickerTarget(target)}
                      className="rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] py-2 text-[11px] font-semibold text-[var(--ana-metin)]"
                    >
                      {target === 'home' ? t('Ev konumunu düzenle') : t('İş konumunu düzenle')}
                    </button>
                  ))}
                </div>

                {/* Yürüme-mesafesi eşiği */}
                <p className="mt-4 mb-2 text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--altmetin)]">{t('Yürüme mesafesi')}</p>
                <div className="flex rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] p-1">
                  {PASSENGER_WALK_OPTIONS.map((opt) => (
                    <button
                      key={opt.meters}
                      type="button"
                      onClick={() => setWalkRadius(opt.meters)}
                      className={`flex-1 rounded-[11px] py-2 text-sm font-semibold ${walkRadius === opt.meters ? 'bg-[var(--baslik)] text-[var(--kart)]' : 'text-[var(--altmetin)]'}`}
                    >
                      {opt.label}
                    </button>
                  ))}
                </div>

                <button
                  type="button"
                  onClick={handleSaveVirtualStopAndMatch}
                  disabled={searching}
                  className="mt-4 w-full rounded-[16px] bg-[var(--ana)] py-4 text-sm font-bold text-[var(--ana-yazi)] disabled:opacity-60"
                >
                  {searching ? t('Sürücüler ölçülüyor…') : t('Sürücüleri bul')}
                </button>

                {message && (
                  <p className="mt-2 rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] px-3 py-2 text-xs text-[var(--altmetin)]">{message}</p>
                )}
              </section>
            )}

            {/* ── Eşleşme listesi ── */}
            {!acceptedRequest && !confirmMatch && matches.length > 0 && (
              <section>
                <p className="mb-2 text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--altmetin)]">{t('Aktif sürücüler')} · {matches.length}</p>
                <div className="space-y-2">
                  {matches.map((match) => (
                    <article
                      key={match.routeOfferId}
                      className={`rounded-[16px] border p-3.5 ${match.routeOfferId === (selectedRouteOfferId ?? bestMatch?.routeOfferId) ? 'border-[var(--ana)] bg-[var(--ana)]/6' : 'border-[var(--kenar)] bg-[var(--zemin)]'}`}
                    >
                      <button type="button" className="w-full text-left" onClick={() => setSelectedRouteOfferId(match.routeOfferId)}>
                        <div className="flex items-start justify-between gap-2">
                          <div className="min-w-0">
                            <h3 className="truncate text-sm font-semibold text-[var(--baslik)]">{match.driverName}</h3>
                            <p className="truncate text-[11px] text-[var(--altmetin)]">{match.routeOriginStopName} {'->'} {match.routeDestinationStopName}</p>
                          </div>
                          <span className={`shrink-0 rounded-full px-2.5 py-0.5 text-[10px] font-semibold ${match.requestable ? 'bg-[var(--ikincil)]/15 text-[var(--ikincil)]' : 'bg-[var(--ana)]/12 text-[var(--ana-metin)]'}`}>
                            {match.requestable ? qualityLabel(match.matchQuality) : rejectionLabel(match.rejectionReason)}
                          </span>
                        </div>
                        {match.meetOthers && (
                          <p className="mt-1 text-[11px] text-[var(--altmetin)]">{t('Bu sürücüyle sık gidiyorsun. Farklı sürücülerle de tanış.')}</p>
                        )}
                        <div className="mt-2 grid grid-cols-3 gap-1.5 text-center text-[11px]">
                          <div className="rounded-[10px] bg-[var(--kart)] py-1.5"><p className="text-[var(--altmetin)]">{t('Biniş')}</p><p className="font-semibold text-[var(--baslik)]">{metersLabel(match.pickupWalkMeters)}</p></div>
                          <div className="rounded-[10px] bg-[var(--kart)] py-1.5"><p className="text-[var(--altmetin)]">{t('Varış ~')}</p><p className="font-semibold text-[var(--baslik)]">{minutesLabel(match.routeDurationSeconds)}</p></div>
                          <div className="rounded-[10px] bg-[var(--kart)] py-1.5"><p className="text-[var(--altmetin)]">{t('Yer')}</p><p className="font-semibold text-[var(--baslik)]">{match.remainingSeats}</p></div>
                        </div>
                      </button>
                      {(() => {
                        // Bu sürücüye zaten bekleyen talep var mı? (backend ikinci talebi 400 ile reddeder)
                        const alreadyRequested = otherRequests.some((r) => r.routeOfferId === match.routeOfferId);
                        return (
                          <button
                            type="button"
                            disabled={!match.requestable || alreadyRequested}
                            onClick={() => { setSelectedRouteOfferId(match.routeOfferId); setConfirmMatch(match); setSheetState('half'); }}
                            className={`mt-2.5 w-full rounded-[12px] py-2.5 text-sm font-semibold disabled:opacity-60 ${alreadyRequested
                              ? 'border border-[var(--ikincil)] bg-[var(--ikincil)]/12 text-[var(--ikincil)]'
                              : 'bg-[var(--ana)] text-[var(--ana-yazi)] disabled:bg-[var(--altmetin)]'}`}
                          >
                            {alreadyRequested
                              ? t('✓ Talep gönderildi · onay bekleniyor')
                              : match.requestable ? t('Rotayı göster') : t('Talep kapalı')}
                          </button>
                        );
                      })()}
                    </article>
                  ))}
                </div>
              </section>
            )}

            {/* ── Taleplerim (gönderilen talepler her zaman görünür) ── */}
            <section>
              <p className="mb-2 text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--altmetin)]">
                {t('Taleplerim')}{otherRequests.length > 0 ? ` · ${otherRequests.length}` : ''}
              </p>
              {otherRequests.length === 0 ? (
                <p className="rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] px-3 py-3 text-xs text-[var(--altmetin)]">
                  {acceptedRequest ? t('Başka bekleyen talep yok.') : t('Henüz gönderdiğin talep yok.')}
                </p>
              ) : (
                <div className="space-y-2">
                  {otherRequests.slice(0, 4).map((request) => (
                    <article key={request.id} className="rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] p-3">
                      <div className="flex items-center justify-between gap-2">
                        <div className="min-w-0">
                          <p className="truncate text-sm font-semibold text-[var(--baslik)]">{request.driverName}</p>
                          <p className="truncate text-[11px] text-[var(--altmetin)]">{t('Biniş {pickup} · Hedef {dest}', { pickup: metersLabel(request.pickupWalkMeters), dest: metersLabel(request.destinationWalkMeters) })}</p>
                        </div>
                        <span className="shrink-0 rounded-full bg-[var(--kart)] px-2.5 py-0.5 text-[10px] font-semibold text-[var(--altmetin)]">{request.status}</span>
                      </div>
                      {canCancelRideRequest(request) && (
                        <button
                          type="button"
                          disabled={cancelRequestMutation.isPending}
                          onClick={() => cancelRequestMutation.mutate(request.id)}
                          className="mt-2 w-full rounded-[12px] border border-red-200 bg-red-50 py-2 text-xs font-semibold text-red-700 disabled:opacity-45"
                        >
                          {t('Talebi iptal et')}
                        </button>
                      )}
                    </article>
                  ))}
                </div>
              )}
            </section>
          </div>
        </BottomSheet>
      </div>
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
