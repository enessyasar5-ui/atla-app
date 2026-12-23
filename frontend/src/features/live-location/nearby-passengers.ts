import { useCallback, useEffect, useState } from 'react';
import { getStompClient } from '../../lib/websocket';
import type { DriverPassengerIntent } from '../../types/api';

/** Sürücü: rotasının yakınında bekleyen yolcular. `onNew` her yeni yolcuda çağrılır; her çizimde değişmemeli (useCallback), yoksa yeniden abone olunur. */
export function useNearbyPassengers(driverId: number | null, hasActiveTrip: boolean, onNew: () => void) {
  const [intents, setIntents] = useState<DriverPassengerIntent[]>([]);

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
            onNew();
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
  }, [driverId, hasActiveTrip, onNew]);

  const removeIntent = useCallback((intentId: number) => {
    setIntents((prev) => prev.filter((i) => i.intentId !== intentId));
  }, []);

  return { intents, removeIntent };
}
