import { useEffect, useRef, useState } from 'react';
import { BRAND } from '../../lib/brand';
import { isSamePoint, type LatLng } from '../../lib/geo';
import { googlePoint, loadGoogleMapsScript } from './google';

const COLORS = { home: BRAND.amber, work: BRAND.ana } as const;

/** A map with one pin that can be dragged. The place belongs to the parent: the map tells about a touch, and draws the place it gets back. */
export function PinMap({ point, kind, title, closeUp, onMove, onBroken }: {
  point: LatLng;
  kind: keyof typeof COLORS;
  title: string;
  /** A new object brings the map closer, for example after a search. */
  closeUp?: { zoom: number } | null;
  onMove: (point: LatLng, how: 'tap' | 'drag') => void;
  onBroken: () => void;
}) {
  const elementRef = useRef<HTMLDivElement | null>(null);
  const [google, setGoogle] = useState<{ map: google.maps.Map; marker: google.maps.Marker } | null>(null);
  const latest = useRef({ point, title, kind, onMove, onBroken });
  const shown = useRef(point);

  useEffect(() => {
    latest.current = { point, title, kind, onMove, onBroken };
  });

  useEffect(() => {
    let closed = false;
    let clean = () => {};
    loadGoogleMapsScript()
      .then(() => {
        const g = window.google?.maps;
        if (closed || !elementRef.current || !g?.Map) return;
        const start = latest.current;
        shown.current = start.point;
        const map = new g.Map(elementRef.current, {
          center: googlePoint(start.point), zoom: 15, disableDefaultUI: true, gestureHandling: 'greedy', clickableIcons: false, backgroundColor: BRAND.haritaZemin,
        });
        const marker = new g.Marker({
          map, draggable: true, position: googlePoint(start.point), title: start.title,
          icon: { path: g.SymbolPath.CIRCLE, fillColor: COLORS[start.kind], fillOpacity: 1, strokeColor: '#ffffff', strokeWeight: 3, scale: 13 },
        });
        const tell = (how: 'tap' | 'drag') => (event: google.maps.MapMouseEvent) => {
          if (!event.latLng) return;
          const place = { latitude: event.latLng.lat(), longitude: event.latLng.lng() };
          if (how === 'drag') shown.current = place; // the finger already put the pin there
          latest.current.onMove(place, how);
        };
        const listeners = [map.addListener('click', tell('tap')), marker.addListener('dragend', tell('drag'))];
        clean = () => {
          listeners.forEach((listener) => listener.remove());
          marker.setMap(null);
        };
        setGoogle({ map, marker });
      })
      .catch(() => { if (!closed) latest.current.onBroken(); });
    return () => {
      closed = true;
      clean();
    };
  }, []);

  useEffect(() => {
    if (!google || isSamePoint(shown.current, point)) return;
    shown.current = point;
    google.marker.setPosition(googlePoint(point));
    google.map.panTo(googlePoint(point));
  }, [google, point]);

  useEffect(() => {
    if (closeUp) google?.map.setZoom(closeUp.zoom);
  }, [google, closeUp]);

  return <div ref={elementRef} className="h-[330px] w-full bg-[var(--kart)]" />;
}
