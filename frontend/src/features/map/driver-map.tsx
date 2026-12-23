import { useEffect, useMemo, useRef, useState } from 'react';
import { BRAND } from '../../lib/brand';
import { type LatLng } from '../../lib/geo';
import { useT } from '../../lib/i18n';
import { getStompClient } from '../../lib/websocket';
import { type DriverPassengerIntent, type RideRequestResponse, type RouteCandidateResponse, type RouteOfferResponse } from '../../types/api';
import { FallbackRouteMap } from './fallback-route-map';
import { googlePoint, loadGoogleMapsScript } from './google';
import { candidateGooglePath, labelAnchor, routePillIcon, routePillText } from './route-pills';
import { routeMapMarkerPoints, routeMapPlan } from './route-plan';

// Boş ama referansı sabit diziler — gereksiz effect tetiklemelerini önler
const EMPTY_REQUESTS: RideRequestResponse[] = [];

const EMPTY_INTENTS: DriverPassengerIntent[] = [];

export type DriverLiveMapMarker = { id: string; point: LatLng; color: string; label: string };

const EMPTY_CANDIDATES: RouteCandidateResponse[] = [];

/**
 * Sürücü için tam-ekran canlı Google haritası.
 * Rotayı (route/candidate) çizer, durakları numaralı işaretler, dinamik eşleşme (intents),
 * bekleyen biniş ve sürücünün canlı GPS konumunu gösterir. Yüklenemezse SVG fallback.
 */
export function DriverLiveMap({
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
