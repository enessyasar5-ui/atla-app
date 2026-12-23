import { useEffect, useState } from 'react';
import type { LatLng } from '../../lib/geo';
import { getStompClient } from '../../lib/websocket';

/** Yolcu: kabul edilmiş yolculuğundaki sürücünün canlı konumu. Yolculuk yoksa (null) dinlemez. */
export function useDriverLocation(trackedTripId: number | null) {
  const [driverLocation, setDriverLocation] = useState<LatLng | null>(null);
  const [driverOffRoute, setDriverOffRoute] = useState(false);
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

  return { driverLocation, driverOffRoute };
}
