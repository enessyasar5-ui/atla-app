import { type PointerEvent, useEffect, useRef, useState } from 'react';
import { BRAND } from '../../lib/brand';
import { clamp, coordinateText, cropRouteBetween, decodePolyline, type LatLng } from '../../lib/geo';
import { useT } from '../../lib/i18n';
import { type RouteMatchResponse } from '../../types/api';
import { googlePoint, loadGoogleMapsScript } from './google';
import { passengerPointToSvg, svgToPassengerPoint } from './svg';

/** İzmir'in ortası: gösterilecek hiçbir yer yokken harita buradan açılır. */
const CITY: LatLng = { latitude: 38.4612, longitude: 27.1618 };

export type PassengerPin = 'pickup' | 'destination';

export function PassengerDragMap({
  pickup,
  destination,
  activePin,
  match,
  driverLocation = null,
  fullScreen = false,
  showRoute = false,
  onChange,
}: {
  /** null: henüz bilinmiyor, çizilmez */
  pickup: LatLng | null;
  destination: LatLng | null;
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
  const pickupPoint = pickup && passengerPointToSvg(pickup);
  const destinationPoint = destination && passengerPointToSvg(destination);

  useEffect(() => {
    let cancelled = false;

    loadGoogleMapsScript()
      .then(() => {
        if (cancelled || !mapContainerRef.current || !window.google?.maps?.Map) {
          return;
        }

        const googleMaps = window.google.maps;
        const map = mapRef.current ?? new googleMaps.Map(mapContainerRef.current, {
          center: googlePoint(pickup ?? destination ?? CITY),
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

        if (journey && pickup && destination) {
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
          if (pickup) pickupMarkerRef.current = new googleMaps.Marker({
            map, draggable: false, position: googlePoint(pickup),
            label: { text: 'B', color: '#ffffff', fontWeight: '700' }, title: t('Biniş'),
            icon: { path: googleMaps.SymbolPath.CIRCLE, fillColor: activePin === 'pickup' ? BRAND.ana : BRAND.pasif, fillOpacity: 1, strokeColor: '#ffffff', strokeWeight: 3, scale: activePin === 'pickup' ? 15 : 12 },
          });
          if (destination) destinationMarkerRef.current = new googleMaps.Marker({
            map, draggable: false, position: googlePoint(destination),
            label: { text: 'H', color: '#ffffff', fontWeight: '700' }, title: t('Hedef'),
            icon: { path: googleMaps.SymbolPath.CIRCLE, fillColor: activePin === 'destination' ? BRAND.murekkep : BRAND.pasif, fillOpacity: 1, strokeColor: '#ffffff', strokeWeight: 3, scale: activePin === 'destination' ? 15 : 12 },
          });
          if (pickup) bounds.extend(googlePoint(pickup));
          if (destination) bounds.extend(googlePoint(destination));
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
    destination?.latitude,
    destination?.longitude,
    match?.routeOfferId,
    pickup?.latitude,
    pickup?.longitude,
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
        {pickupPoint && destinationPoint && <line x1={pickupPoint.x} y1={pickupPoint.y} x2={destinationPoint.x} y2={destinationPoint.y} stroke="var(--ana)" strokeDasharray="2 2" strokeWidth="0.9" opacity="0.8" />}

        {pickupPoint && <g onPointerDown={(event) => handlePointerDown(event, 'pickup')} className="cursor-grab">
          <circle cx={pickupPoint.x} cy={pickupPoint.y} r="7.5" fill="var(--ana)" opacity="0.2" />
          <circle cx={pickupPoint.x} cy={pickupPoint.y} r="4.2" fill="var(--ana)" />
          <circle cx={pickupPoint.x} cy={pickupPoint.y} r="1.6" fill="var(--kart)" />
        </g>}

        {destinationPoint && <g onPointerDown={(event) => handlePointerDown(event, 'destination')} className="cursor-grab">
          <circle cx={destinationPoint.x} cy={destinationPoint.y} r="7.5" fill="var(--ikincil)" opacity="0.2" />
          <circle cx={destinationPoint.x} cy={destinationPoint.y} r="4.2" fill="var(--ikincil)" />
          <circle cx={destinationPoint.x} cy={destinationPoint.y} r="1.6" fill="var(--kart)" />
        </g>}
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
