import axios from 'axios';
import { useAppStore } from '../store/app-store';
import type {
  AppMode,
  EventResponse,
  DriverCommuteLocationPayload,
  DriverProfileResponse,
  LoginPayload,
  LoginResponse,
  PassengerIntentRequestPayload,
  PassengerIntentResponse,
  PlaceResult,
  PlaceSuggestion,
  ProfileResponse,
  RideRequestCreatePayload,
  RideRequestResponse,
  RideRequestScope,
  RouteCandidatePayload,
  RouteCandidateResponse,
  RouteMatchPayload,
  RouteMatchResponse,
  RouteOfferCreatePayload,
  RouteOfferResponse,
  RegisterPayload,
  ReservationResponse,
  StopSuggestionPayload,
  TripSessionResponse,
  VirtualStopResponse,
} from '../types/api';

const contextMap: Record<AppMode, 'INDIVIDUAL' | 'COMPANY'> = {
  individual: 'INDIVIDUAL',
  corporate: 'COMPANY',
};

function resolveDefaultApiBaseUrl() {
  // Aynı origin'den geç (Vite dev proxy /api → backend 8080). Böylece localhost, LAN IP
  // ve Cloudflare tünel domaini ayrımı olmadan çalışır; :8080'i ayrıca açmaya gerek kalmaz.
  if (typeof window !== 'undefined') {
    return window.location.origin;
  }

  return 'http://localhost:8080';
}

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? resolveDefaultApiBaseUrl(),
  timeout: 15000, // istekler sonsuza kadar askıda kalmasın (backend yeniden başlarken donmayı önler)
});

api.interceptors.request.use((config) => {
  const token = useAppStore.getState().token;
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status;

    if (status === 401) {
      useAppStore.getState().logout();
      if (typeof window !== 'undefined' && window.location.pathname !== '/auth') {
        window.location.assign('/auth');
      }
    }

    return Promise.reject(error);
  },
);

export async function login(payload: LoginPayload) {
  const { data } = await api.post<LoginResponse>('/api/auth/login', payload);
  return data;
}

export async function register(payload: RegisterPayload) {
  const { data } = await api.post<string>('/api/auth/register', payload);
  return data;
}

export async function fetchProfile() {
  const { data } = await api.get<ProfileResponse>('/api/me');
  return data;
}

export async function fetchDriverProfile() {
  const { data } = await api.get<DriverProfileResponse>('/api/drivers/me');
  return data;
}

export async function updatePassengerCommuteLocations(payload: DriverCommuteLocationPayload) {
  const { data } = await api.patch<ProfileResponse>('/api/me/commute-locations', payload);
  return data;
}

// ── Adres arama (backend → Google Places/Geocoding; web ve mobil aynı uçları kullanır) ──
export async function searchPlaces(query: string, sessionToken: string, near?: { latitude: number; longitude: number }) {
  const { data } = await api.get<PlaceSuggestion[]>('/api/places/autocomplete', {
    params: { q: query, sessionToken, lat: near?.latitude, lng: near?.longitude },
  });
  return data;
}

export async function fetchPlace(placeId: string, sessionToken: string) {
  const { data } = await api.get<PlaceResult>(`/api/places/${encodeURIComponent(placeId)}`, { params: { sessionToken } });
  return data;
}

export async function reverseGeocode(latitude: number, longitude: number) {
  const { data } = await api.get<PlaceResult>('/api/places/reverse', { params: { lat: latitude, lng: longitude } });
  return data;
}

export async function updateContext(mode: AppMode) {
  const { data } = await api.patch<ProfileResponse>('/api/me/context', {
    activeContext: contextMap[mode],
  });
  return data;
}

export async function fetchEvents(mode: AppMode) {
  const { data } = await api.get<EventResponse[]>('/api/events', {
    params: { context: contextMap[mode] },
  });
  return data;
}

export async function fetchEventDetail(eventId: number) {
  const { data } = await api.get<EventResponse>(`/api/events/${eventId}`);
  return data;
}

export async function fetchReservations() {
  const { data } = await api.get<ReservationResponse[]>('/api/reservations');
  return data;
}

export async function createReservation(eventId: number, packageId?: number, byCar?: boolean) {
  const params: Record<string, string | number | boolean> = {};
  if (packageId != null) params.packageId = packageId;
  if (byCar) params.byCar = true;
  const { data } = await api.post<ReservationResponse>(`/api/reservations/events/${eventId}`, null, {
    params: Object.keys(params).length ? params : undefined,
  });
  return data;
}

export async function fetchMyRoutes() {
  const { data } = await api.get<RouteOfferResponse[]>('/api/routes/mine');
  return data;
}

export async function fetchRouteCandidates(payload: RouteCandidatePayload) {
  const { data } = await api.post<RouteCandidateResponse[]>('/api/routes/candidates', payload);
  return data;
}

export async function createRoute(payload: RouteOfferCreatePayload) {
  const { data } = await api.post<RouteOfferResponse>('/api/routes', payload);
  return data;
}

export async function startRouteTrip(routeOfferId: number) {
  const { data } = await api.post<TripSessionResponse>(`/api/routes/${routeOfferId}/start`);
  return data;
}

export async function updateRouteSeats(routeOfferId: number, availableSeats: number) {
  const { data } = await api.patch<RouteOfferResponse>(`/api/routes/${routeOfferId}/seats`, null, {
    params: { availableSeats },
  });
  return data;
}

export async function endRouteTrip(routeOfferId: number) {
  const { data } = await api.patch<TripSessionResponse>(`/api/routes/${routeOfferId}/end`);
  return data;
}

export async function matchRoutes(payload: RouteMatchPayload) {
  const { data } = await api.post<RouteMatchResponse[]>('/api/routes/matches', payload);
  return data;
}

export async function createRideRequest(payload: RideRequestCreatePayload) {
  const { data } = await api.post<RideRequestResponse>('/api/routes/requests', payload);
  return data;
}

export async function fetchRideRequests(scope: RideRequestScope) {
  const { data } = await api.get<RideRequestResponse[]>('/api/routes/requests', {
    params: { scope },
  });
  return data;
}

export async function updateRideRequestStatus(rideRequestId: number, status: string) {
  const { data } = await api.patch<RideRequestResponse>(`/api/routes/requests/${rideRequestId}/status`, null, {
    params: { status },
  });
  return data;
}

/** Yolcu "bindim" onayı — sürücü puanı bu onaya bağlı. */
export async function confirmBoarding(rideRequestId: number) {
  const { data } = await api.post<RideRequestResponse>(`/api/routes/requests/${rideRequestId}/boarding`);
  return data;
}

export async function createStopSuggestion(payload: StopSuggestionPayload) {
  const { data } = await api.post<VirtualStopResponse>('/api/stops/suggestions', payload);
  return data;
}

// ── Yolcu niyeti (dinamik eşleştirme) ──────────────────────────────────────
export async function createIntent(payload: PassengerIntentRequestPayload) {
  const { data } = await api.post<PassengerIntentResponse>('/api/intents', payload);
  return data;
}

/** Sürücü, yakındaki bir niyeti kabul eder → onaylı RideRequest'e dönüşür. */
export async function acceptIntent(intentId: number) {
  const { data } = await api.post<RideRequestResponse>(`/api/intents/${intentId}/accept`);
  return data;
}

/** Sunucunun tek tip hata cevabı: {status, code, message, fieldErrors?, traceId?}. */
export interface ApiErrorInfo {
  status?: number;
  code?: string;
  message?: string;
  traceId?: string;
}

export function apiError(err: unknown): ApiErrorInfo {
  const resp = (err as { response?: { status?: number; data?: unknown } })?.response;
  const data = resp?.data;
  if (data && typeof data === 'object') {
    const d = data as { code?: string; message?: string; traceId?: string };
    return { status: resp?.status, code: d.code, message: d.message, traceId: d.traceId };
  }
  return { status: resp?.status, message: typeof data === 'string' ? data : (err as Error)?.message };
}
