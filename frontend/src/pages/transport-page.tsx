import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { PointerEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  acceptIntent,
  createIntent,
  createRideRequest,
  createRoute,
  createStopSuggestion,
  endRouteTrip,
  fetchDriverProfile,
  fetchMyRoutes,
  fetchRideRequests,
  fetchPlace,
  fetchRouteCandidates,
  reverseGeocode,
  searchPlaces,
  matchRoutes,
  startRouteTrip,
  updatePassengerCommuteLocations,
  updateRideRequestStatus,
  confirmBoarding,
  updateRouteSeats,
} from '../lib/api';
import { getStompClient } from '../lib/websocket';
import { OwnStopPicker, type OwnStopChoice } from '../features/own-stop/own-stop';
import { PassengerBoardingPin } from '../features/boarding-pin/boarding-pin';
import { RatingPrompt } from '../features/trip-rating/trip-rating';
import { SafetyActions } from '../features/trip-safety/trip-safety';
import { BRAND } from '../lib/brand';
import { t, useT } from '../lib/i18n';
import type { PlaceSuggestion } from '../types/api';
import { useAppStore } from '../store/app-store';
import {
  DriverIdleScreen,
  DriverRouteSelectionScreen,
  DriverActiveTripScreen,
  TripSummaryScreen,
} from './transport/driver-screen';
import type { DriverPassengerIntent } from './transport/driver-screen';
import { BottomSheet, type SheetState } from '../components/bottom-sheet';
import type {
  AppMode,
  DriverCommuteLocationPayload,
  ProfileResponse,
  RideRequestResponse,
  RouteCandidatePayload,
  RouteCandidateResponse,
  RouteGeometryPoint,
  RouteMatchResponse,
  RouteOfferCreatePayload,
  RouteOfferResponse,
  VirtualStopResponse,
} from '../types/api';

type PassengerPin = 'pickup' | 'destination';
type DriverPanelState = 'request' | 'stops' | 'trip';
type DriverCommuteTarget = 'home' | 'work';
type DriverCommuteDirection = 'toWork' | 'toHome';

type LatLng = {
  latitude: number;
  longitude: number;
};

type DriverCommuteLocation = LatLng & {
  address: string;
  placeId?: string;
};

type RouteMapStopMarker = {
  id: string;
  sequence: number;
  label: string;
  title: string;
  subtitle: string;
  point: LatLng;
  displayPoint: LatLng;
  offset: number;
  count?: number;
};

type RouteMapMarkerPoint = {
  id: string;
  kind: 'origin' | 'destination' | 'stop' | 'cluster';
  label: string;
  title: string;
  subtitle?: string;
  point: LatLng;
  displayPoint: LatLng;
  count?: number;
};

declare global {
  interface Window {
    google?: any;
    __transportGoogleMapsPromise?: Promise<void>;
    __transportGoogleMapsInit?: () => void;
  }
}

const passengerBounds = {
  minLatitude: 38.37,
  maxLatitude: 38.62,
  minLongitude: 26.82,
  maxLongitude: 27.28,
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

function metersLabel(value?: number | null) {
  if (value === null || value === undefined) {
    return t('Olculmedi');
  }

  if (value >= 1000) {
    return `${(value / 1000).toFixed(1)} km`;
  }

  return `${Math.round(value)} m`;
}

function minutesLabel(seconds?: number | null) {
  if (!seconds) {
    return t('Sure yok');
  }

  return t('{count} dk', { count: Math.max(1, Math.round(seconds / 60)) });
}

/** Türkçe araç rengi adını CSS rengine eşler (kabul kartındaki renk noktası için). */
function cssColorFor(name?: string | null): string {
  const map: Record<string, string> = {
    beyaz: '#F4F4F4', siyah: '#1C1C1C', gri: '#9CA3AF', gumus: '#C7CCD1', 'gümüş': '#C7CCD1',
    kirmizi: '#DC2626', 'kırmızı': '#DC2626', mavi: '#2563EB', lacivert: '#1E3A8A',
    yesil: '#16A34A', 'yeşil': '#16A34A', sari: '#EAB308', 'sarı': '#EAB308',
    turuncu: '#EA580C', kahverengi: '#92400E', bordo: '#7F1D1D',
  };
  return map[(name ?? '').trim().toLowerCase()] ?? '#AFA79C';
}

function qualityLabel(quality?: string | null) {
  switch (quality) {
    case 'EXCELLENT':
      return t('Cok uygun');
    case 'GOOD':
      return t('Uygun');
    case 'FAIR':
      return t('Yurunebilir');
    case 'FAR':
      return t('Uzak');
    case 'WRONG_DIRECTION':
      return t('Ters yon');
    default:
      return quality ?? t('Bekliyor');
  }
}

function rejectionLabel(reason?: string | null) {
  switch (reason) {
    case 'NO_SEATS':
      return t('Uygun yer yok');
    case 'ROUTE_ORDER_MISMATCH':
      return t('Bu rota hedef yonune gitmiyor');
    case 'PICKUP_TOO_FAR':
      return t('Binis noktasi rotaya uzak');
    case 'DESTINATION_TOO_FAR':
      return t('Hedef rota bitisine uzak');
    case 'ROUTE_GEOMETRY_MISSING':
      return t('Rota geometrisi hazir degil');
    case 'NO_SAFE_STOP_POINT':
      return t('Yakında aracın güvenle durabileceği nokta yok');
    default:
      return reason ?? null;
  }
}

/** Biniş/iniş noktasının türü: ESHOT durağı adıyla, yoksa cadde/sokak. */
function stopPointLabel(type?: string | null, name?: string | null) {
  switch (type) {
    case 'BUS_STOP':
      return name ? t('ESHOT durağı: {name}', { name }) : t('ESHOT durağı');
    case 'MAIN_STREET':
      return t('Ana cadde üzeri');
    case 'SIDE_STREET':
      return t('Ara sokak');
    default:
      return null;
  }
}

/** Google encoded polyline → koordinatlar (yaya rotasını haritada çizmek için). */
function decodePolyline(encoded: string): LatLng[] {
  const points: LatLng[] = [];
  let index = 0;
  let lat = 0;
  let lng = 0;
  while (index < encoded.length) {
    for (const axis of [0, 1]) {
      let result = 0;
      let shift = 0;
      let byte: number;
      do {
        byte = encoded.charCodeAt(index++) - 63;
        result |= (byte & 0x1f) << shift;
        shift += 5;
      } while (byte >= 0x20 && index < encoded.length);
      const delta = result & 1 ? ~(result >> 1) : result >> 1;
      if (axis === 0) lat += delta; else lng += delta;
    }
    points.push({ latitude: lat / 1e5, longitude: lng / 1e5 });
  }
  return points;
}

function canCancelRideRequest(request: RideRequestResponse) {
  return request.status === 'PENDING' || request.status === 'APPROVED';
}

function coordinateText(point?: LatLng | null) {
  if (point == null || typeof point.latitude !== 'number' || typeof point.longitude !== 'number') {
    return '—';
  }
  return `${point.latitude.toFixed(5)}, ${point.longitude.toFixed(5)}`;
}

function isSameCoordinate(left: LatLng, right: LatLng) {
  return Math.abs(left.latitude - right.latitude) < 0.0003
    && Math.abs(left.longitude - right.longitude) < 0.0003;
}

function clamp(value: number, min: number, max: number) {
  return Math.max(min, Math.min(max, value));
}

function passengerPointToSvg(point: LatLng) {
  const x = ((point.longitude - passengerBounds.minLongitude)
    / (passengerBounds.maxLongitude - passengerBounds.minLongitude)) * 100;
  const y = ((passengerBounds.maxLatitude - point.latitude)
    / (passengerBounds.maxLatitude - passengerBounds.minLatitude)) * 100;

  return {
    x: clamp(x, 4, 96),
    y: clamp(y, 4, 96),
  };
}

function svgToPassengerPoint(x: number, y: number) {
  return {
    latitude: passengerBounds.maxLatitude
      - (y / 100) * (passengerBounds.maxLatitude - passengerBounds.minLatitude),
    longitude: passengerBounds.minLongitude
      + (x / 100) * (passengerBounds.maxLongitude - passengerBounds.minLongitude),
  };
}

function routeBounds(points: RouteGeometryPoint[]) {
  const latitudes = points.map((point) => point.latitude);
  const longitudes = points.map((point) => point.longitude);
  const minLatitude = Math.min(...latitudes);
  const maxLatitude = Math.max(...latitudes);
  const minLongitude = Math.min(...longitudes);
  const maxLongitude = Math.max(...longitudes);
  const latitudePadding = Math.max((maxLatitude - minLatitude) * 0.18, 0.002);
  const longitudePadding = Math.max((maxLongitude - minLongitude) * 0.18, 0.002);

  return {
    minLatitude: minLatitude - latitudePadding,
    maxLatitude: maxLatitude + latitudePadding,
    minLongitude: minLongitude - longitudePadding,
    maxLongitude: maxLongitude + longitudePadding,
  };
}

function projectRoutePoint(point: RouteGeometryPoint, bounds: ReturnType<typeof routeBounds>) {
  return {
    x: ((point.longitude - bounds.minLongitude) / (bounds.maxLongitude - bounds.minLongitude)) * 100,
    y: ((bounds.maxLatitude - point.latitude) / (bounds.maxLatitude - bounds.minLatitude)) * 100,
  };
}

/** Yol dizisinde verilen noktaya en yakın indeks (basit karesel mesafe). */
function nearestIndexOnPath(path: Array<{ latitude: number; longitude: number }>, target: { latitude: number; longitude: number }): number {
  let best = 0;
  let bestDist = Infinity;
  for (let i = 0; i < path.length; i++) {
    const dLat = path[i].latitude - target.latitude;
    const dLng = path[i].longitude - target.longitude;
    const dist = dLat * dLat + dLng * dLng;
    if (dist < bestDist) { bestDist = dist; best = i; }
  }
  return best;
}

/**
 * Sürücünün tam rotasını yolcunun YALNIZ kendi ayağına kırp: biniş→iniş dilimi.
 * Sürücü konum gizliliği — yolcu, biniş durağından öncesini (sürücünün nereden geldiğini) görmez.
 */
function cropRouteBetween<T extends { latitude: number; longitude: number }>(
  path: T[],
  from: { latitude: number; longitude: number },
  to: { latitude: number; longitude: number },
): Array<{ latitude: number; longitude: number }> {
  if (path.length < 2) return [from, to];
  let i = nearestIndexOnPath(path, from);
  let j = nearestIndexOnPath(path, to);
  if (i > j) { const t = i; i = j; j = t; } // rota yönünü koru
  const slice = path.slice(i, j + 1);
  // Uçları tam biniş/iniş noktalarına sabitle (temiz başlangıç/bitiş)
  return [from, ...slice, to];
}

function routePolyline(points: RouteGeometryPoint[]) {
  if (points.length < 2) {
    return '';
  }

  const bounds = routeBounds(points);
  return points
    .map((point) => {
      const projected = projectRoutePoint(point, bounds);
      return `${projected.x.toFixed(2)},${projected.y.toFixed(2)}`;
    })
    .join(' ');
}

function routeMarker(point: LatLng, points: RouteGeometryPoint[]) {
  const bounds = routeBounds(points);
  return projectRoutePoint(point, bounds);
}

function googlePoint(point: LatLng) {
  return {
    lat: point.latitude,
    lng: point.longitude,
  };
}

function distanceBetweenMeters(left: LatLng, right: LatLng) {
  const latitudeMeters = (left.latitude - right.latitude) * 111_320;
  const averageLatitude = ((left.latitude + right.latitude) / 2) * (Math.PI / 180);
  const longitudeMeters = (left.longitude - right.longitude) * 111_320 * Math.cos(averageLatitude);
  return Math.sqrt(latitudeMeters ** 2 + longitudeMeters ** 2);
}

function pointToSegmentDistanceMeters(point: LatLng, start: LatLng, end: LatLng) {
  const averageLatitude = ((point.latitude + start.latitude + end.latitude) / 3) * (Math.PI / 180);
  const toXY = (candidate: LatLng) => ({
    x: candidate.longitude * 111_320 * Math.cos(averageLatitude),
    y: candidate.latitude * 111_320,
  });
  const p = toXY(point);
  const a = toXY(start);
  const b = toXY(end);
  const dx = b.x - a.x;
  const dy = b.y - a.y;
  const lengthSquared = dx * dx + dy * dy;

  if (lengthSquared === 0) {
    return distanceBetweenMeters(point, start);
  }

  const t = clamp(((p.x - a.x) * dx + (p.y - a.y) * dy) / lengthSquared, 0, 1);
  const projected = {
    x: a.x + t * dx,
    y: a.y + t * dy,
  };

  return Math.sqrt((p.x - projected.x) ** 2 + (p.y - projected.y) ** 2);
}

function distanceToRoutePathMeters(point: LatLng, path: LatLng[]) {
  if (path.length < 2) {
    return Number.POSITIVE_INFINITY;
  }

  return path.slice(0, -1).reduce((minimumDistance, start, index) => Math.min(
    minimumDistance,
    pointToSegmentDistanceMeters(point, start, path[index + 1]),
  ), Number.POSITIVE_INFINITY);
}

function pathWithRequiredWaypoints(path: RouteGeometryPoint[] | undefined, origin: LatLng, waypoints: LatLng[], destination: LatLng) {
  const basePath = path && path.length >= 2 ? path : [origin, destination];
  if (waypoints.length === 0) {
    return basePath;
  }

  const missesWaypoint = waypoints.some((waypoint) => distanceToRoutePathMeters(waypoint, basePath) > 250);
  return missesWaypoint ? [origin, ...waypoints, destination] : basePath;
}

function stopDistanceLabel(value?: number | null) {
  if (value !== null && value !== undefined && value <= 15) {
    return t('rota uzeri');
  }
  return metersLabel(value);
}

function offsetDisplayPoint(point: LatLng, index: number, count: number) {
  if (count <= 1) {
    return point;
  }

  const angle = (index / count) * Math.PI * 2;
  const radiusMeters = 22 + count * 4;
  const latitudeOffset = (Math.sin(angle) * radiusMeters) / 111_320;
  const longitudeOffset = (Math.cos(angle) * radiusMeters)
    / (111_320 * Math.cos(point.latitude * (Math.PI / 180)));

  return {
    latitude: point.latitude + latitudeOffset,
    longitude: point.longitude + longitudeOffset,
  };
}

function sortedApprovedRequests(requests: RideRequestResponse[]) {
  return requests
    .filter((request) => request.status === 'APPROVED')
    .slice()
    .sort((left, right) => (left.pickupRouteOffsetMeters ?? 0) - (right.pickupRouteOffsetMeters ?? 0));
}

function buildRouteStopMarkers(requests: RideRequestResponse[], destination: LatLng): RouteMapStopMarker[] {
  const baseMarkers = sortedApprovedRequests(requests)
    .filter((request) => !isSameCoordinate({
      latitude: request.originLatitude,
      longitude: request.originLongitude,
    }, destination))
    .map((request, index) => ({
      id: `stop-${request.id}`,
      sequence: index + 1,
      label: String(index + 1),
      title: t('Durak {n}', { n: index + 1 }),
      subtitle: `${request.passengerName} · ${stopDistanceLabel(request.pickupWalkMeters)}`,
      point: {
        latitude: request.originLatitude,
        longitude: request.originLongitude,
      },
      displayPoint: {
        latitude: request.originLatitude,
        longitude: request.originLongitude,
      },
      offset: request.pickupRouteOffsetMeters ?? index,
    }));

  const groups: RouteMapStopMarker[][] = [];
  baseMarkers.forEach((marker) => {
    const group = groups.find((candidate) => distanceBetweenMeters(candidate[0].point, marker.point) < 35);
    if (group) {
      group.push(marker);
    } else {
      groups.push([marker]);
    }
  });

  return groups.flatMap((group) => {
    if (group.length >= 4) {
      const averagePoint = group.reduce((accumulator, marker) => ({
        latitude: accumulator.latitude + marker.point.latitude / group.length,
        longitude: accumulator.longitude + marker.point.longitude / group.length,
      }), { latitude: 0, longitude: 0 });
      return [{
        id: `cluster-${group.map((marker) => marker.sequence).join('-')}`,
        sequence: group[0].sequence,
        label: String(group.length),
        title: t('{count} durak', { count: group.length }),
        subtitle: t('Durak {from}-{to}', { from: group[0].sequence, to: group[group.length - 1].sequence }),
        point: averagePoint,
        displayPoint: averagePoint,
        offset: group[0].offset,
        count: group.length,
      }];
    }

    return group.map((marker, index) => ({
      ...marker,
      displayPoint: offsetDisplayPoint(marker.point, index, group.length),
    }));
  });
}

function dedupeRouteWaypoints(points: Array<LatLng & { offset: number }>, destination: LatLng) {
  const seenWaypoints = new Set<string>();
  return points
    .sort((left, right) => left.offset - right.offset)
    .filter((point) => !isSameCoordinate(point, destination))
    .filter((point) => {
      const key = `${point.latitude.toFixed(5)},${point.longitude.toFixed(5)}`;
      if (seenWaypoints.has(key)) {
        return false;
      }
      seenWaypoints.add(key);
      return true;
    });
}

function pickupRouteWaypoints(requests: RideRequestResponse[], destination: LatLng) {
  return dedupeRouteWaypoints(sortedApprovedRequests(requests).map((request) => ({
    latitude: request.originLatitude,
    longitude: request.originLongitude,
    offset: request.pickupRouteOffsetMeters ?? 0,
  })), destination);
}

function googleMapsRouteUrl(route: RouteOfferResponse, requests: RideRequestResponse[]) {
  const destination = {
    latitude: route.destinationLatitude,
    longitude: route.destinationLongitude,
  };
  const waypoints = pickupRouteWaypoints(requests, destination)
    .map((point) => `${point.latitude},${point.longitude}`);

  const params = new URLSearchParams({
    api: '1',
    origin: `${route.originLatitude},${route.originLongitude}`,
    destination: `${route.destinationLatitude},${route.destinationLongitude}`,
    travelmode: 'driving',
  });

  if (waypoints.length > 0) {
    params.set('waypoints', waypoints.join('|'));
  }

  return `https://www.google.com/maps/dir/?${params.toString()}`;
}

function openExternalUrl(url: string) {
  window.open(url, '_blank', 'noopener,noreferrer');
}

function loadGoogleMapsScript() {
  // googleapi: anahtar koda/repoya yazilmaz, frontend/.env dosyasindaki VITE_GOOGLE_MAPS_API_KEY'den okunur
  const apiKey = import.meta.env.VITE_GOOGLE_MAPS_API_KEY;
  if (!apiKey) {
    return Promise.reject(new Error('VITE_GOOGLE_MAPS_API_KEY is not configured'));
  }

  if (window.google?.maps?.Map) {
    return ensureGoogleMapsGeometryLibrary();
  }

  const currentScript = document.querySelector<HTMLScriptElement>('script[data-transport-google-maps="true"]');
  if (window.__transportGoogleMapsPromise && currentScript?.src.includes('callback=__transportGoogleMapsInit')) {
    return window.__transportGoogleMapsPromise.then(() => ensureGoogleMapsGeometryLibrary());
  }

  currentScript?.remove();

  window.__transportGoogleMapsPromise = new Promise<void>((resolve, reject) => {
    const timeout = window.setTimeout(() => reject(new Error('Google Maps script load timed out')), 8000);
    window.__transportGoogleMapsInit = () => {
      window.clearTimeout(timeout);
      resolve();
    };

    const script = document.createElement('script');
    script.src = `https://maps.googleapis.com/maps/api/js?key=${encodeURIComponent(apiKey)}&language=tr&region=TR&libraries=geometry,routes&loading=async&callback=__transportGoogleMapsInit`;
    script.async = true;
    script.defer = true;
    script.dataset.transportGoogleMaps = 'true';
    script.addEventListener('error', () => {
      window.clearTimeout(timeout);
      reject(new Error('Google Maps script failed to load'));
    }, { once: true });
    document.head.appendChild(script);
  });

  return window.__transportGoogleMapsPromise.then(() => ensureGoogleMapsGeometryLibrary());
}

async function ensureGoogleMapsGeometryLibrary() {
  const googleMaps = window.google?.maps;
  if (!googleMaps) {
    return;
  }

  if (googleMaps.geometry?.encoding && googleMaps.DirectionsService && googleMaps.DirectionsRenderer) {
    return;
  }

  if (typeof googleMaps.importLibrary === 'function') {
    const geometryLibrary = googleMaps.geometry?.encoding
      ? null
      : googleMaps.importLibrary('geometry');
    const routesLibrary = (!googleMaps.DirectionsService || !googleMaps.DirectionsRenderer)
      ? googleMaps.importLibrary('routes')
      : null;

    const [, routes] = await Promise.all([geometryLibrary, routesLibrary]);
    if (routes) {
      googleMaps.DirectionsService = googleMaps.DirectionsService ?? routes.DirectionsService;
      googleMaps.DirectionsRenderer = googleMaps.DirectionsRenderer ?? routes.DirectionsRenderer;
    }
  }
}

function routeMapPlan({
  route,
  requests = [],
  candidate,
  match,
}: {
  route?: RouteOfferResponse;
  requests?: RideRequestResponse[];
  candidate?: RouteCandidateResponse;
  match?: RouteMatchResponse;
}) {
  if (candidate?.routePath && candidate.routePath.length >= 2) {
    return {
      origin: candidate.routePath[0],
      destination: candidate.routePath[candidate.routePath.length - 1],
      waypoints: [],
      stopMarkers: [],
      path: candidate.routePath,
      encodedPolyline: candidate.routeEncodedPolyline ?? null,
    };
  }

  if (route) {
    const origin = {
      latitude: route.originLatitude,
      longitude: route.originLongitude,
    };
    const destination = {
      latitude: route.destinationLatitude,
      longitude: route.destinationLongitude,
    };
    const waypoints = pickupRouteWaypoints(requests, destination);
    const stopMarkers = buildRouteStopMarkers(requests, destination);
    return {
      origin,
      destination,
      waypoints,
      stopMarkers,
      path: pathWithRequiredWaypoints(route.routePath, origin, waypoints, destination),
      encodedPolyline: route.routeEncodedPolyline ?? null,
    };
  }

  if (match) {
    const destination = {
      latitude: match.routeDestinationLatitude,
      longitude: match.routeDestinationLongitude,
    };
    const waypoints = [
      match.pickupLatitude && match.pickupLongitude
        ? {
          latitude: match.pickupLatitude,
          longitude: match.pickupLongitude,
          offset: match.pickupRouteOffsetMeters ?? 0,
        }
        : null,
      match.dropoffLatitude && match.dropoffLongitude
        ? {
          latitude: match.dropoffLatitude,
          longitude: match.dropoffLongitude,
          offset: match.dropoffRouteOffsetMeters ?? match.pickupRouteOffsetMeters ?? 0,
        }
        : null,
    ].filter((point): point is LatLng & { offset: number } => point !== null);

    return {
      origin: {
        latitude: match.routeOriginLatitude,
        longitude: match.routeOriginLongitude,
      },
      destination,
      waypoints: dedupeRouteWaypoints(waypoints, destination),
      stopMarkers: match.pickupLatitude && match.pickupLongitude
        ? [{
          id: `match-${match.routeOfferId}`,
          sequence: 1,
          label: '1',
          title: t('Durak {n}', { n: 1 }),
          subtitle: `${match.driverName} · ${stopDistanceLabel(match.pickupWalkMeters)}`,
          point: {
            latitude: match.pickupLatitude,
            longitude: match.pickupLongitude,
          },
          displayPoint: {
            latitude: match.pickupLatitude,
            longitude: match.pickupLongitude,
          },
          offset: match.pickupRouteOffsetMeters ?? 0,
        }]
        : [],
      path: match.routePath && match.routePath.length >= 2
        ? match.routePath
        : [
          {
            latitude: match.routeOriginLatitude,
            longitude: match.routeOriginLongitude,
          },
          ...dedupeRouteWaypoints(waypoints, destination),
          destination,
        ],
      encodedPolyline: match.routeEncodedPolyline ?? null,
    };
  }

  return null;
}

function routeMapMarkerPoints(plan: NonNullable<ReturnType<typeof routeMapPlan>>): RouteMapMarkerPoint[] {
  return [
    {
      id: 'origin',
      kind: 'origin',
      label: 'A',
      title: t('Kalkis'),
      point: plan.origin,
      displayPoint: plan.origin,
    },
    ...plan.stopMarkers.map((marker) => ({
      id: marker.id,
      kind: marker.count ? 'cluster' as const : 'stop' as const,
      label: marker.label,
      title: marker.title,
      subtitle: marker.subtitle,
      point: marker.point,
      displayPoint: marker.displayPoint,
      count: marker.count,
    })),
    {
      id: 'destination',
      kind: 'destination',
      label: 'B',
      title: t('Varis'),
      point: plan.destination,
      displayPoint: plan.destination,
    },
  ];
}

function FallbackRouteMap({
  route,
  requests = [],
  candidate,
  match,
}: {
  route?: RouteOfferResponse;
  requests?: RideRequestResponse[];
  candidate?: RouteCandidateResponse;
  match?: RouteMatchResponse;
}) {
  const t = useT();
  const plan = routeMapPlan({ route, requests, candidate, match });
  const routePoints = plan?.path ?? [];
  const markerPoints = plan ? routeMapMarkerPoints(plan) : [];

  return (
    <div className="overflow-hidden rounded-[24px] border border-[var(--kenar)] bg-[var(--kart)]">
      <svg className="h-[270px] w-full" viewBox="0 0 100 100" preserveAspectRatio="none">
        <rect width="100" height="100" fill="var(--kart)" />
        <path d="M0 23 H100 M0 48 H100 M0 73 H100 M22 0 V100 M49 0 V100 M76 0 V100" stroke="var(--kenar)" strokeWidth="0.6" />
        <path d="M5 90 C20 65 27 72 45 48 S69 23 95 12" stroke="var(--kenar)" strokeWidth="6" fill="none" strokeLinecap="round" opacity="0.42" />

        {routePoints.length >= 2 ? (
          <polyline
            points={routePolyline(routePoints)}
            fill="none"
            stroke="var(--ana)"
            strokeWidth="2.4"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        ) : (
          <path d="M12 78 C30 40 51 64 88 20" stroke="var(--ana)" strokeWidth="2.4" fill="none" strokeLinecap="round" />
        )}

        {routePoints.length >= 2
          ? markerPoints
            .filter((marker) => marker.kind === 'origin' || marker.kind === 'destination')
            .map((marker) => {
              const markerPosition = routeMarker(marker.point, routePoints);
              const fill = marker.kind === 'origin' ? 'var(--corp-accent)' : 'var(--ikincil)';
              return (
                <g key={marker.id}>
                  <circle cx={markerPosition.x} cy={markerPosition.y} r="3.2" fill={fill} />
                  <text x={markerPosition.x} y={markerPosition.y + 1.3} textAnchor="middle" fontSize="3.5" fontWeight="700" fill="white">
                    {marker.label}
                  </text>
                </g>
              );
            })
          : null}

        {routePoints.length >= 2
          ? markerPoints
            .filter((marker) => marker.kind === 'stop' || marker.kind === 'cluster')
            .map((marker) => {
              const pickup = routeMarker(marker.displayPoint, routePoints);
              const labelX = clamp(pickup.x + 5, 10, 77);
              const labelY = clamp(pickup.y - 5, 9, 88);
            return (
              <g key={marker.id}>
                <circle cx={pickup.x} cy={pickup.y} r="7.2" fill="var(--ana)" opacity="0.22" />
                <circle cx={pickup.x} cy={pickup.y} r="4.6" fill="var(--ana)" stroke="white" strokeWidth="0.7" />
                <text x={pickup.x} y={pickup.y + 1.5} textAnchor="middle" fontSize="4.2" fontWeight="700" fill="white">
                  {marker.label}
                </text>
                <rect x={labelX} y={labelY - 4.8} width="21" height="8" rx="3.2" fill="var(--kart)" stroke="var(--kenar)" opacity="0.96" />
                <text x={labelX + 10.5} y={labelY + 0.7} textAnchor="middle" fontSize="3.4" fontWeight="700" fill="var(--baslik)">
                  {marker.kind === 'cluster' ? t('{count} durak', { count: marker.count ?? 0 }) : t('Durak {n}', { n: marker.label })}
                </text>
              </g>
            );
          })
          : null}
      </svg>
    </div>
  );
}

// Boş ama referansı sabit diziler — gereksiz effect tetiklemelerini önler
const EMPTY_REQUESTS: RideRequestResponse[] = [];
const EMPTY_INTENTS: DriverPassengerIntent[] = [];

type DriverLiveMapMarker = { id: string; point: LatLng; color: string; label: string };
const EMPTY_CANDIDATES: RouteCandidateResponse[] = [];

/** Aday rotanın Google LatLng dizisi (önce encoded polyline, yoksa routePath). */
function candidateGooglePath(g: any, candidate: RouteCandidateResponse): any[] {
  const decoded = candidate.routeEncodedPolyline && g.geometry?.encoding
    ? g.geometry.encoding.decodePath(candidate.routeEncodedPolyline)
    : [];
  return decoded.length > 1 ? decoded : (candidate.routePath ?? []).map(googlePoint);
}

/**
 * Etiketin konacağı nokta: `path` üzerinde `reference` rotasından EN UZAK nokta.
 * Alternatif rotaların çoğu önerilen rotayla üst üste biner; etiketi ayrıştıkları yere
 * koyarsak hangi çizgiye ait olduğu net olur (Google Maps de böyle yapar).
 */
function labelAnchor(path: any[], reference: any[]): any | null {
  if (path.length === 0) return null;
  if (reference.length === 0) return path[Math.floor(path.length / 2)];
  const lat = (p: any) => (typeof p.lat === 'function' ? p.lat() : p.lat);
  const lng = (p: any) => (typeof p.lng === 'function' ? p.lng() : p.lng);
  const pathStep = Math.max(1, Math.floor(path.length / 150));
  const refStep = Math.max(1, Math.floor(reference.length / 300));
  let best = path[Math.floor(path.length / 2)];
  let bestDistance = -1;
  for (let i = 0; i < path.length; i += pathStep) {
    const cosLat = Math.cos((lat(path[i]) * Math.PI) / 180);
    let nearest = Infinity;
    for (let j = 0; j < reference.length; j += refStep) {
      const dx = (lng(path[i]) - lng(reference[j])) * cosLat;
      const dy = lat(path[i]) - lat(reference[j]);
      nearest = Math.min(nearest, dx * dx + dy * dy);
    }
    if (nearest > bestDistance) {
      bestDistance = nearest;
      best = path[i];
    }
  }
  return best;
}

/** Balon metni: "4 durak · 32 dk" */
function routePillText(candidate: RouteCandidateResponse) {
  const minutes = Math.max(1, Math.round((candidate.durationSeconds ?? 0) / 60));
  return t('{stops} durak · {minutes} dk', { stops: candidate.coveredStopCount, minutes });
}

/** Rota üstündeki balon (SVG). Seçili rota dolu renkli, diğerleri beyaz. */
function routePillIcon(g: any, text: string, selected: boolean) {
  const width = Math.round(18 + text.length * 7.2);
  const height = 26;
  const fill = selected ? BRAND.ana : '#FFFFFF';
  const color = selected ? '#FFFFFF' : BRAND.murekkep;
  const stroke = selected ? '#FFFFFF' : BRAND.pasif;
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}">`
    + `<rect x="1" y="1" width="${width - 2}" height="${height - 2}" rx="12" fill="${fill}" stroke="${stroke}" stroke-width="1.5"/>`
    + `<text x="50%" y="17.5" text-anchor="middle" font-family="Onest,Segoe UI,Arial,sans-serif" font-size="12" font-weight="700" fill="${color}">${text}</text>`
    + '</svg>';
  return {
    url: `data:image/svg+xml;charset=UTF-8,${encodeURIComponent(svg)}`,
    scaledSize: new g.Size(width, height),
    anchor: new g.Point(width / 2, height / 2),
  };
}

/**
 * Sürücü için tam-ekran canlı Google haritası.
 * Rotayı (route/candidate) çizer, durakları numaralı işaretler, dinamik eşleşme (intents),
 * bekleyen biniş ve sürücünün canlı GPS konumunu gösterir. Yüklenemezse SVG fallback.
 */
function DriverLiveMap({
  route,
  candidate,
  requests = EMPTY_REQUESTS,
  pendingPickup = null,
  intents = EMPTY_INTENTS,
  markers = [],
  liveLocation = false,
  fallbackCenter,
  publishTripId,
  alternatives = EMPTY_CANDIDATES,
  onSelectCandidate,
}: {
  route?: RouteOfferResponse;
  candidate?: RouteCandidateResponse;
  /** Rota seçim ekranı: seçili olmayan adaylar silik çizilir, tıklanınca seçilir */
  alternatives?: RouteCandidateResponse[];
  onSelectCandidate?: (candidateKey: string) => void;
  requests?: RideRequestResponse[];
  pendingPickup?: LatLng | null;
  intents?: DriverPassengerIntent[];
  markers?: DriverLiveMapMarker[];
  liveLocation?: boolean;
  fallbackCenter?: LatLng;
  publishTripId?: number;
}) {
  const t = useT();
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<any>(null);
  const routeLineRef = useRef<any>(null);
  const routeMarkersRef = useRef<any[]>([]);
  const customMarkersRef = useRef<any[]>([]);
  const alternativeOverlaysRef = useRef<any[]>([]);
  const onSelectCandidateRef = useRef(onSelectCandidate);
  onSelectCandidateRef.current = onSelectCandidate;
  const intentMarkersRef = useRef<any[]>([]);
  const pendingMarkerRef = useRef<any>(null);
  const liveMarkerRef = useRef<any>(null);
  const liveCenteredRef = useRef(false);
  const lastPublishRef = useRef(0);
  const [status, setStatus] = useState<'loading' | 'ready' | 'fallback'>('loading');

  const plan = useMemo(
    () => routeMapPlan({ route, requests, candidate }),
    [route, requests, candidate],
  );
  const markersKey = markers
    .map((m) => `${m.id}:${m.point.latitude.toFixed(5)},${m.point.longitude.toFixed(5)}`)
    .join('|');
  const centerKey = fallbackCenter
    ? `${fallbackCenter.latitude.toFixed(4)},${fallbackCenter.longitude.toFixed(4)}`
    : '';
  const alternativesKey = alternatives.map((a) => a.candidateKey).join('|');

  // Harita + rota + sabit işaretçiler (ev/iş)
  useEffect(() => {
    let cancelled = false;
    if (!mapRef.current) setStatus('loading'); // harita zaten varsa yeniden çizimde overlay parlamasın

    loadGoogleMapsScript()
      .then(() => {
        if (cancelled || !containerRef.current || !window.google?.maps?.Map) {
          return;
        }
        const g = window.google.maps;
        const center = plan
          ? googlePoint(plan.origin)
          : fallbackCenter
            ? googlePoint(fallbackCenter)
            : { lat: 38.4612, lng: 27.1618 };

        const map = mapRef.current ?? new g.Map(containerRef.current, {
          center,
          zoom: 12,
          disableDefaultUI: true,
          gestureHandling: 'greedy',
          clickableIcons: false,
          backgroundColor: BRAND.haritaZemin,
        });
        mapRef.current = map;

        routeLineRef.current?.setMap(null);
        routeMarkersRef.current.forEach((m) => m.setMap(null));
        routeMarkersRef.current = [];
        customMarkersRef.current.forEach((m) => m.setMap(null));
        customMarkersRef.current = [];
        alternativeOverlaysRef.current.forEach((o) => o.setMap(null));
        alternativeOverlaysRef.current = [];

        const bounds = new g.LatLngBounds();
        let pointCount = 0;
        const selectedPath = candidate ? candidateGooglePath(g, candidate) : [];

        // Seçili olmayan aday rotalar: gri, silik, seçili rotanın ALTINDA. Tıklayınca o rota seçilir.
        alternatives.forEach((alt) => {
          const altPath = candidateGooglePath(g, alt);
          if (altPath.length < 2) return;
          const select = () => onSelectCandidateRef.current?.(alt.candidateKey);
          const line = new g.Polyline({
            path: altPath,
            map,
            strokeColor: BRAND.alternatif,
            strokeOpacity: 0.55,
            strokeWeight: 7,
            zIndex: 1,
            clickable: true,
          });
          line.addListener('click', select);
          alternativeOverlaysRef.current.push(line);
          altPath.forEach((p: any) => bounds.extend(p));
          pointCount += altPath.length;

          const anchor = labelAnchor(altPath, selectedPath);
          if (anchor) {
            const pill = new g.Marker({
              map,
              position: anchor,
              icon: routePillIcon(g, routePillText(alt), false),
              zIndex: 50,
              clickable: true,
            });
            pill.addListener('click', select);
            alternativeOverlaysRef.current.push(pill);
          }
        });

        // Seçili rotanın balonu — yalnız alternatif varsa (tek rotada gereksiz kalabalık)
        if (candidate && alternatives.length > 0 && selectedPath.length > 1) {
          const others = alternatives.flatMap((alt) => candidateGooglePath(g, alt));
          const anchor = labelAnchor(selectedPath, others);
          if (anchor) {
            alternativeOverlaysRef.current.push(new g.Marker({
              map,
              position: anchor,
              icon: routePillIcon(g, routePillText(candidate), true),
              zIndex: 60,
              clickable: false,
            }));
          }
        }

        if (plan) {
          const decoded = plan.encodedPolyline && g.geometry?.encoding
            ? g.geometry.encoding.decodePath(plan.encodedPolyline)
            : [];
          const path = decoded.length > 1 ? decoded : plan.path.map(googlePoint);
          routeLineRef.current = new g.Polyline({
            path,
            map,
            strokeColor: BRAND.ana,
            strokeOpacity: 0.95,
            strokeWeight: 6,
            zIndex: 10, // silik alternatiflerin üstünde
          });
          path.forEach((p: any) => { bounds.extend(p); pointCount += 1; });

          // Kayıtlı yol-takipli rota (encoded polyline) yoksa düz çizgi kalmasın:
          // Google Directions ile gerçek yol rotasını çiz, gelince polyline'ı yola oturt.
          if (decoded.length <= 1 && g.DirectionsService) {
            try {
              const ds = new g.DirectionsService();
              ds.route({
                origin: googlePoint(plan.origin),
                destination: googlePoint(plan.destination),
                waypoints: plan.waypoints.map((w) => ({ location: googlePoint(w), stopover: true })),
                travelMode: g.TravelMode.DRIVING,
              }, (res: any, st: string) => {
                if (cancelled || !routeLineRef.current) return;
                if ((st === 'OK' || st === g.DirectionsStatus?.OK) && res?.routes?.[0]?.overview_path) {
                  routeLineRef.current.setPath(res.routes[0].overview_path);
                }
              });
            } catch { /* Directions yoksa düz çizgi fallback kalır */ }
          }

          routeMapMarkerPoints(plan).forEach((mp) => {
            const isStop = mp.kind === 'stop' || mp.kind === 'cluster';
            const marker = new g.Marker({
              map,
              position: googlePoint(mp.displayPoint),
              label: { text: mp.label, color: '#ffffff', fontWeight: '700', fontSize: isStop ? '13px' : '11px' },
              title: mp.title,
              icon: {
                path: g.SymbolPath.CIRCLE,
                fillColor: mp.kind === 'origin' ? BRAND.amber : mp.kind === 'destination' ? BRAND.murekkep : BRAND.ana,
                fillOpacity: 1,
                strokeColor: '#ffffff',
                strokeWeight: isStop ? 3 : 2,
                scale: isStop ? 14 : 9,
              },
              zIndex: isStop ? 30 : 20,
            });
            routeMarkersRef.current.push(marker);
            bounds.extend(googlePoint(mp.displayPoint));
            pointCount += 1;
          });
        }

        markers.forEach((cm) => {
          const marker = new g.Marker({
            map,
            position: googlePoint(cm.point),
            label: { text: cm.label, color: '#ffffff', fontWeight: '700', fontSize: '11px' },
            title: cm.id,
            icon: {
              path: g.SymbolPath.CIRCLE,
              fillColor: cm.color,
              fillOpacity: 1,
              strokeColor: '#ffffff',
              strokeWeight: 2,
              scale: 11,
            },
          });
          customMarkersRef.current.push(marker);
          bounds.extend(googlePoint(cm.point));
          pointCount += 1;
        });

        if (pointCount > 1 && !bounds.isEmpty()) {
          // Rota seçim ekranında alttaki panel haritanın ~%60'ını kapatıyor: rotaları
          // panelin üstündeki görünür alana sığdır (yoksa alternatifler panelin altında kalır).
          const height = containerRef.current?.clientHeight ?? 0;
          map.fitBounds(bounds, alternatives.length > 0 && height > 0
            ? { top: 90, left: 40, right: 40, bottom: Math.round(height * 0.6) }
            : 64);
        } else if (pointCount === 1) {
          map.setCenter(center);
          map.setZoom(14);
        }

        setStatus('ready');
      })
      .catch(() => {
        if (!cancelled) setStatus('fallback');
      });

    return () => { cancelled = true; };
  }, [plan, markersKey, centerKey, alternativesKey]); // eslint-disable-line react-hooks/exhaustive-deps

  // Dinamik eşleşme — yakında yolcu (mavi)
  useEffect(() => {
    if (status !== 'ready' || !mapRef.current || !window.google?.maps) return;
    const g = window.google.maps;
    intentMarkersRef.current.forEach((m) => m.setMap(null));
    intentMarkersRef.current = intents.map((intent) => new g.Marker({
      map: mapRef.current,
      position: { lat: intent.stopLatitude, lng: intent.stopLongitude },
      title: `${intent.passengerName} — ${intent.stopName}`,
      icon: {
        path: g.SymbolPath.CIRCLE,
        fillColor: BRAND.vurgu,
        fillOpacity: 0.9,
        strokeColor: '#ffffff',
        strokeWeight: 2.5,
        scale: 8,
      },
      zIndex: 40,
    }));
  }, [intents, status]);

  // Onay bekleyen biniş noktası (turuncu halka)
  useEffect(() => {
    if (status !== 'ready' || !mapRef.current || !window.google?.maps) return;
    const g = window.google.maps;
    pendingMarkerRef.current?.setMap(null);
    if (pendingPickup) {
      pendingMarkerRef.current = new g.Marker({
        map: mapRef.current,
        position: googlePoint(pendingPickup),
        title: t('Bekleyen biniş'),
        icon: {
          path: g.SymbolPath.CIRCLE,
          fillColor: BRAND.ana,
          fillOpacity: 0.25,
          strokeColor: BRAND.ana,
          strokeWeight: 2,
          scale: 16,
        },
        zIndex: 35,
      });
    }
  }, [pendingPickup, status]);

  // Canlı konum — sürücünün GPS'i (görsel "buradasın")
  useEffect(() => {
    if (!liveLocation || status !== 'ready' || !navigator.geolocation || !window.google?.maps) return;
    const g = window.google.maps;
    const watchId = navigator.geolocation.watchPosition(
      (pos) => {
        const p = { lat: pos.coords.latitude, lng: pos.coords.longitude };
        if (!liveMarkerRef.current) {
          liveMarkerRef.current = new g.Marker({
            map: mapRef.current,
            title: t('Konumun'),
            zIndex: 9999,
            icon: {
              path: g.SymbolPath.CIRCLE,
              fillColor: BRAND.ikincil,
              fillOpacity: 1,
              strokeColor: '#ffffff',
              strokeWeight: 3,
              scale: 7,
            },
          });
        }
        liveMarkerRef.current.setPosition(p);
        // Canlı konumu yolculara yayınla (throttle ~4 sn)
        if (publishTripId && Date.now() - lastPublishRef.current > 4000) {
          lastPublishRef.current = Date.now();
          try {
            const client = getStompClient();
            if (client.connected) {
              client.publish({
                destination: `/app/trip/${publishTripId}/location`,
                body: JSON.stringify({ latitude: p.lat, longitude: p.lng, heading: pos.coords.heading ?? null }),
              });
            }
          } catch { /* bağlantı yok — yoksay */ }
        }
        if (!liveCenteredRef.current && !plan && markers.length === 0) {
          mapRef.current.panTo(p);
          liveCenteredRef.current = true;
        }
      },
      () => { /* izin yok / hata — sessiz geç */ },
      { enableHighAccuracy: true, maximumAge: 5000, timeout: 12000 },
    );
    return () => navigator.geolocation.clearWatch(watchId);
  }, [liveLocation, status]); // eslint-disable-line react-hooks/exhaustive-deps

  if (status === 'fallback') {
    return (
      <div className="flex h-full w-full items-center justify-center bg-[var(--zemin)] p-4">
        <div className="w-full">
          <FallbackRouteMap route={route} requests={requests} candidate={candidate} />
          <p className="mt-3 text-center text-xs text-[var(--altmetin)]">{t('Google Maps yüklenemedi — basit rota görünümü.')}</p>
        </div>
      </div>
    );
  }

  return (
    <div className="relative h-full w-full">
      <div ref={containerRef} className="h-full w-full" />
      {status === 'loading' && (
        <div className="absolute inset-0 flex items-center justify-center bg-[var(--zemin)]">
          <p className="text-sm text-[var(--altmetin)]">{t('Harita yükleniyor…')}</p>
        </div>
      )}
    </div>
  );
}

function PassengerDragMap({
  pickup,
  destination,
  activePin,
  match,
  driverLocation = null,
  fullScreen = false,
  showRoute = false,
  onChange,
}: {
  pickup: LatLng;
  destination: LatLng;
  activePin: PassengerPin;
  match?: RouteMatchResponse | null;
  driverLocation?: LatLng | null;
  fullScreen?: boolean;
  showRoute?: boolean;
  onChange: (pin: PassengerPin, point: LatLng) => void;
}) {
  const t = useT();
  const svgRef = useRef<SVGSVGElement | null>(null);
  const mapContainerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<any>(null);
  const pickupMarkerRef = useRef<any>(null);
  const destinationMarkerRef = useRef<any>(null);
  const routePolylineRef = useRef<any>(null);
  const driverMarkerRef = useRef<any>(null);
  const snapMarkersRef = useRef<any[]>([]);
  const walkLinesRef = useRef<any[]>([]);
  const [mapStatus, setMapStatus] = useState<'loading' | 'google' | 'fallback'>('loading');
  const [dragging, setDragging] = useState<PassengerPin | null>(null);

  // "Biniş/İniş yerini göster": haritayı iki noktayı (yolcu ↔ sanal durak) kapsayacak şekilde yakınlaştır
  useEffect(() => {
    const onFocus = (event: Event) => {
      const detail = (event as CustomEvent<{ from: LatLng; to: LatLng }>).detail;
      const googleMaps = window.google?.maps;
      if (!detail || !mapRef.current || !googleMaps) return;
      const focusBounds = new googleMaps.LatLngBounds();
      focusBounds.extend(googlePoint(detail.from));
      focusBounds.extend(googlePoint(detail.to));
      // Alttaki panel haritanın alt yarısını kapatır: noktaları üstteki görünür alana sığdır
      const height = mapContainerRef.current?.clientHeight ?? 0;
      mapRef.current.fitBounds(focusBounds, { top: 90, left: 50, right: 50, bottom: Math.max(80, Math.round(height * 0.55)) });
      if (mapRef.current.getZoom() > 18) mapRef.current.setZoom(18);
    };
    window.addEventListener('atla:map-focus', onFocus);
    return () => window.removeEventListener('atla:map-focus', onFocus);
  }, []);
  const pickupPoint = passengerPointToSvg(pickup);
  const destinationPoint = passengerPointToSvg(destination);

  useEffect(() => {
    let cancelled = false;

    loadGoogleMapsScript()
      .then(() => {
        if (cancelled || !mapContainerRef.current || !window.google?.maps?.Map) {
          return;
        }

        const googleMaps = window.google.maps;
        const map = mapRef.current ?? new googleMaps.Map(mapContainerRef.current, {
          center: googlePoint(pickup),
          zoom: 12,
          disableDefaultUI: true,
          gestureHandling: 'greedy',
          clickableIcons: false,
          backgroundColor: BRAND.haritaZemin,
        });
        mapRef.current = map;

        pickupMarkerRef.current?.setMap(null);
        destinationMarkerRef.current?.setMap(null);
        routePolylineRef.current?.setMap(null);
        snapMarkersRef.current.forEach((m) => m.setMap(null));
        snapMarkersRef.current = [];
        walkLinesRef.current.forEach((l) => l.setMap(null));
        walkLinesRef.current = [];

        const bounds = new googleMaps.LatLngBounds();
        // Yürüme çizgisi: koyu mürekkep noktalı çizgi (araba rotası yeşil düz çizgiden ayrılsın)
        const dash = { icon: { path: 'M 0,-1 0,1', strokeColor: BRAND.murekkep, strokeOpacity: 1, strokeWeight: 4, scale: 3 }, offset: '0', repeat: '10px' };
        const journey = showRoute
          && match?.pickupLatitude != null && match?.pickupLongitude != null
          && match?.dropoffLatitude != null && match?.dropoffLongitude != null;

        if (journey) {
          // ── Aşamalı yolculuk: yürü (Google) → araba rotası → yürü (Google) ──
          const snappedPickup: LatLng = { latitude: match!.pickupLatitude as number, longitude: match!.pickupLongitude as number };
          const snappedDropoff: LatLng = { latitude: match!.dropoffLatitude as number, longitude: match!.dropoffLongitude as number };

          // Araba rotası — GİZLİLİK: yolcu sürücünün tüm rotasını değil, yalnız kendi
          // ayağını görür (biniş→iniş dilimi). Biniş öncesi (sürücünün geldiği yer) gizlenir.
          const fullPath = match?.routePath ?? [];
          const routePath = fullPath.length > 1
            ? cropRouteBetween(fullPath, snappedPickup, snappedDropoff)
            : [snappedPickup, snappedDropoff];
          if (routePath.length > 1) {
            routePath.forEach((point) => bounds.extend(googlePoint(point)));
            routePolylineRef.current = new googleMaps.Polyline({
              path: routePath.map(googlePoint), map,
              strokeColor: BRAND.ana, strokeOpacity: 0.95, strokeWeight: 5,
            });
          }

          // Rotadaki biniş (B) ve iniş (H) noktaları
          const mk = (point: LatLng, label: string, color: string) => {
            bounds.extend(googlePoint(point));
            snapMarkersRef.current.push(new googleMaps.Marker({
              map, position: googlePoint(point), title: label,
              label: { text: label, color: '#ffffff', fontSize: '11px', fontWeight: '700' }, zIndex: 40,
              icon: { path: googleMaps.SymbolPath.CIRCLE, fillColor: color, fillOpacity: 1, strokeColor: '#ffffff', strokeWeight: 2, scale: 9 },
            }));
          };
          mk(snappedPickup, 'B', BRAND.ana);
          mk(snappedDropoff, 'H', BRAND.murekkep);

          // Sanal durak etiketleri: biniş/iniş noktasının adı (ESHOT durağıysa adıyla)
          const stopCaption = (type?: string | null, name?: string | null, fallback?: string) =>
            type === 'BUS_STOP' && name ? `🚏 ${name}` : type === 'MAIN_STREET' ? t('Ana cadde üzeri') : type === 'SIDE_STREET' ? t('Ara sokak') : fallback ?? '';
          const caption = (point: LatLng, title: string, text: string) => {
            if (!text) return;
            const info = new googleMaps.InfoWindow({
              content: `<div style="font:600 12px Onest,system-ui,sans-serif;color:${BRAND.murekkep}">${title}<div style="font-weight:500">${text.replace(/[<>&]/g, '')}</div></div>`,
              position: googlePoint(point),
              disableAutoPan: true,
              pixelOffset: new googleMaps.Size(0, -12),
            });
            info.open({ map });
            snapMarkersRef.current.push({ setMap: (value: unknown) => { if (value === null) info.close(); } });
          };
          caption(snappedPickup, t('Biniş noktan'), stopCaption(match?.pickupPointType, match?.pickupPointName, t('Biniş')));
          caption(snappedDropoff, t('İniş noktan'), stopCaption(match?.dropoffPointType, match?.dropoffPointName, t('İniş')));

          // Gerçek uçlar (sen / varış) — küçük noktalar
          snapMarkersRef.current.push(new googleMaps.Marker({ map, position: googlePoint(pickup), title: t('Sen'), zIndex: 35, icon: { path: googleMaps.SymbolPath.CIRCLE, fillColor: BRAND.ikincil, fillOpacity: 1, strokeColor: '#ffffff', strokeWeight: 2, scale: 6 } }));
          snapMarkersRef.current.push(new googleMaps.Marker({ map, position: googlePoint(destination), title: t('Varış'), zIndex: 35, icon: { path: googleMaps.SymbolPath.CIRCLE, fillColor: BRAND.murekkep, fillOpacity: 1, strokeColor: '#ffffff', strokeWeight: 2, scale: 6 } }));
          bounds.extend(googlePoint(pickup));
          bounds.extend(googlePoint(destination));

          // Yürüme rotaları (Google Directions WALKING) — yeşil kesikli; başarısızsa düz kesikli
          const drawWalk = (from: LatLng, to: LatLng, encoded?: string | null) => {
            // Backend zaten gerçek yaya rotasını verdiyse onu çiz (Google Routes, WALK)
            if (encoded) {
              const path = decodePolyline(encoded);
              if (path.length > 1) {
                path.forEach((point) => bounds.extend(googlePoint(point)));
                walkLinesRef.current.push(new googleMaps.Polyline({ map, path: path.map(googlePoint), strokeOpacity: 0, icons: [dash], zIndex: 30 }));
                return;
              }
            }
            const placeholder = new googleMaps.Polyline({ map, path: [googlePoint(from), googlePoint(to)], strokeOpacity: 0, icons: [dash] });
            walkLinesRef.current.push(placeholder);
            try {
              const ds = new googleMaps.DirectionsService();
              ds.route({ origin: googlePoint(from), destination: googlePoint(to), travelMode: googleMaps.TravelMode.WALKING }, (res: any, status: string) => {
                if (cancelled) return;
                if (status === 'OK' && res?.routes?.[0]?.overview_path) {
                  placeholder.setMap(null);
                  walkLinesRef.current.push(new googleMaps.Polyline({ map, path: res.routes[0].overview_path, strokeOpacity: 0, icons: [dash] }));
                }
              });
            } catch { /* Directions yoksa düz kesikli kalır */ }
          };
          drawWalk(pickup, snappedPickup, match?.pickupWalkPolyline);
          drawWalk(snappedDropoff, destination, match?.dropoffWalkPolyline);
        } else {
          // ── Arama modu: B/H pinleri SALT-GÖSTERİM (rota yok) ──
          // Konum düzenleme YALNIZ "Ev/İş konumunu düzenle" butonları + picker'dan yapılır.
          // Canlı haritanın kendisinden sürükle-bırak/tıkla ile düzenleme KAPALI (kullanıcı isteği).
          pickupMarkerRef.current = new googleMaps.Marker({
            map, draggable: false, position: googlePoint(pickup),
            label: { text: 'B', color: '#ffffff', fontWeight: '700' }, title: t('Biniş'),
            icon: { path: googleMaps.SymbolPath.CIRCLE, fillColor: activePin === 'pickup' ? BRAND.ana : BRAND.pasif, fillOpacity: 1, strokeColor: '#ffffff', strokeWeight: 3, scale: activePin === 'pickup' ? 15 : 12 },
          });
          destinationMarkerRef.current = new googleMaps.Marker({
            map, draggable: false, position: googlePoint(destination),
            label: { text: 'H', color: '#ffffff', fontWeight: '700' }, title: t('Hedef'),
            icon: { path: googleMaps.SymbolPath.CIRCLE, fillColor: activePin === 'destination' ? BRAND.murekkep : BRAND.pasif, fillOpacity: 1, strokeColor: '#ffffff', strokeWeight: 3, scale: activePin === 'destination' ? 15 : 12 },
          });
          bounds.extend(googlePoint(pickup));
          bounds.extend(googlePoint(destination));
        }

        if (!bounds.isEmpty()) {
          // Tam ekranda alttaki panel haritanın ~yarısını kapatıyor: pinleri panelin üstündeki
          // görünür alana sığdır (yoksa hedef pini panelin arkasında kalıyordu).
          const height = mapContainerRef.current?.clientHeight ?? 0;
          map.fitBounds(bounds, fullScreen && height > 0
            ? { top: 100, left: 50, right: 50, bottom: Math.round(height * 0.55) }
            : 42);
        }
        setMapStatus('google');
      })
      .catch(() => setMapStatus('fallback'));

    return () => {
      cancelled = true;
    };
  }, [
    activePin,
    destination.latitude,
    destination.longitude,
    match?.routeOfferId,
    pickup.latitude,
    pickup.longitude,
    showRoute,
    fullScreen,
    onChange,
  ]);

  // Sürücünün canlı konumu (WebSocket) — hareketli işaretçi
  useEffect(() => {
    if (mapStatus !== 'google' || !mapRef.current || !window.google?.maps) {
      return;
    }
    const googleMaps = window.google.maps;
    if (!driverLocation) {
      driverMarkerRef.current?.setMap(null);
      driverMarkerRef.current = null;
      return;
    }
    if (!driverMarkerRef.current) {
      driverMarkerRef.current = new googleMaps.Marker({
        map: mapRef.current,
        title: t('Sürücü'),
        zIndex: 50,
        icon: {
          path: googleMaps.SymbolPath.CIRCLE,
          fillColor: BRAND.ikincil,
          fillOpacity: 1,
          strokeColor: '#ffffff',
          strokeWeight: 3,
          scale: 8,
        },
      });
    }
    driverMarkerRef.current.setPosition(googlePoint(driverLocation));
  }, [driverLocation, mapStatus]);

  function updateFromPointer(event: PointerEvent<SVGElement>, pin: PassengerPin) {
    const rect = svgRef.current?.getBoundingClientRect();
    if (!rect) {
      return;
    }

    const x = clamp(((event.clientX - rect.left) / rect.width) * 100, 4, 96);
    const y = clamp(((event.clientY - rect.top) / rect.height) * 100, 4, 96);
    onChange(pin, svgToPassengerPoint(x, y));
  }

  function handlePointerDown(event: PointerEvent<SVGElement>, pin: PassengerPin) {
    setDragging(pin);
    event.currentTarget.setPointerCapture(event.pointerId);
    updateFromPointer(event, pin);
  }

  function handlePointerMove(event: PointerEvent<SVGSVGElement>) {
    if (!dragging) {
      return;
    }
    updateFromPointer(event, dragging);
  }

  if (mapStatus !== 'fallback') {
    if (fullScreen) {
      // Tam-ekran arka plan: kart süslemesi/koordinat panelleri yok, harita backdrop'u doldurur
      return (
        <div className="absolute inset-0">
          {/* Not: "Haritaya dokun" ipucu kaldırıldı — haritadan pin seçme kapalı (yalnız Ev/İş
              düzenleme ve yön butonları), ipucu yanıltıyor ve başlığın üstüne biniyordu. */}
          <div ref={mapContainerRef} className="h-full w-full bg-[var(--kart)]" />
        </div>
      );
    }
    return (
      <div className="overflow-hidden rounded-[26px] border border-[var(--kenar)] bg-[var(--kart)]">
        <div className="relative">
          <div ref={mapContainerRef} className="h-[310px] w-full bg-[var(--kart)]" />
          <div className="pointer-events-none absolute left-3 top-3 rounded-full border border-[var(--kenar)] bg-[var(--kart)]/90 px-3 py-1 text-[10px] font-semibold text-[var(--altmetin)] backdrop-blur">
            {mapStatus === 'google' ? t('Google canlı harita') : t('Google harita yukleniyor')}
          </div>
          <div className="pointer-events-none absolute bottom-3 left-3 right-3 rounded-[14px] border border-[var(--kenar)] bg-[var(--kart)]/95 px-3 py-2 text-[10px] font-semibold text-[var(--altmetin)] shadow-sm backdrop-blur">
            {activePin === 'pickup' ? t('Haritaya dokun: binis noktasini sec') : t('Haritaya dokun: hedef noktasini sec')}
          </div>
        </div>
        <div className="grid grid-cols-2 gap-2 p-3 text-[11px] text-[var(--altmetin)]">
          <div className="rounded-[14px] border border-[var(--kenar)] bg-white/35 p-3">
            <p className="font-semibold text-[var(--baslik)]">{t('Binis pini')}</p>
            <p className="mt-1">{coordinateText(pickup)}</p>
          </div>
          <div className="rounded-[14px] border border-[var(--kenar)] bg-white/35 p-3">
            <p className="font-semibold text-[var(--baslik)]">{t('Hedef pini')}</p>
            <p className="mt-1">{coordinateText(destination)}</p>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className={fullScreen ? 'absolute inset-0 bg-[var(--kart)] p-0' : 'rounded-[26px] border border-[var(--kenar)] bg-[var(--kart)] p-3'}>
      <svg
        ref={svgRef}
        className={`${fullScreen ? 'h-full' : 'h-[310px]'} w-full touch-none rounded-[22px] bg-[var(--kart)]`}
        viewBox="0 0 100 100"
        preserveAspectRatio="none"
        onPointerMove={handlePointerMove}
        onPointerUp={() => setDragging(null)}
        onPointerCancel={() => setDragging(null)}
      >
        <defs>
          <linearGradient id="transport-passenger-map" x1="0" x2="1" y1="0" y2="1">
            <stop offset="0%" style={{ stopColor: 'var(--zemin)' }} />
            <stop offset="52%" style={{ stopColor: 'var(--kart)' }} />
            <stop offset="100%" style={{ stopColor: 'var(--kenar)' }} />
          </linearGradient>
        </defs>
        <rect width="100" height="100" fill="url(#transport-passenger-map)" />
        <path d="M0 18 H100 M0 42 H100 M0 67 H100 M0 88 H100 M15 0 V100 M38 0 V100 M62 0 V100 M84 0 V100" stroke="var(--kenar)" strokeWidth="0.35" opacity="0.8" />
        <path d="M7 76 C24 61 35 63 49 47 C65 28 78 30 94 16" stroke="var(--kenar)" strokeWidth="2.2" fill="none" strokeLinecap="round" opacity="0.55" />
        <path d="M12 28 C28 32 42 24 57 38 S83 54 92 38" stroke="var(--kenar)" strokeWidth="1.6" fill="none" strokeLinecap="round" opacity="0.45" />
        <line x1={pickupPoint.x} y1={pickupPoint.y} x2={destinationPoint.x} y2={destinationPoint.y} stroke="var(--ana)" strokeDasharray="2 2" strokeWidth="0.9" opacity="0.8" />

        <g onPointerDown={(event) => handlePointerDown(event, 'pickup')} className="cursor-grab">
          <circle cx={pickupPoint.x} cy={pickupPoint.y} r="7.5" fill="var(--ana)" opacity="0.2" />
          <circle cx={pickupPoint.x} cy={pickupPoint.y} r="4.2" fill="var(--ana)" />
          <circle cx={pickupPoint.x} cy={pickupPoint.y} r="1.6" fill="var(--kart)" />
        </g>

        <g onPointerDown={(event) => handlePointerDown(event, 'destination')} className="cursor-grab">
          <circle cx={destinationPoint.x} cy={destinationPoint.y} r="7.5" fill="var(--ikincil)" opacity="0.2" />
          <circle cx={destinationPoint.x} cy={destinationPoint.y} r="4.2" fill="var(--ikincil)" />
          <circle cx={destinationPoint.x} cy={destinationPoint.y} r="1.6" fill="var(--kart)" />
        </g>
      </svg>
      {!fullScreen && (
        <div className="mt-3 grid grid-cols-2 gap-2 text-[11px] text-[var(--altmetin)]">
          <div className="rounded-[14px] border border-[var(--kenar)] bg-white/35 p-3">
            <p className="font-semibold text-[var(--baslik)]">{t('Binis pini')}</p>
            <p className="mt-1">{coordinateText(pickup)}</p>
          </div>
          <div className="rounded-[14px] border border-[var(--kenar)] bg-white/35 p-3">
            <p className="font-semibold text-[var(--baslik)]">{t('Hedef pini')}</p>
            <p className="mt-1">{coordinateText(destination)}</p>
          </div>
        </div>
      )}
    </div>
  );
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
    (r) => (r.status === 'APPROVED' || r.status === 'PENDING') && r.activeTripId,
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
