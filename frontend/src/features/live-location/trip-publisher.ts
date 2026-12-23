import { useEffect, useRef } from 'react';
import { getStompClient } from '../../lib/websocket';
import type { OwnPosition } from './own-position';

const EVERY = 4000;

/** Sürücü: canlı konumunu yolculara yayınlar, en fazla dört saniyede bir. Yolculuk yoksa hiçbir şey göndermez. */
export function useTripPublisher(tripId: number | undefined, position: OwnPosition | null) {
  const last = useRef(0);

  useEffect(() => {
    if (!tripId || !position || Date.now() - last.current <= EVERY) return;
    const client = getStompClient();
    if (!client.connected) return;
    try {
      client.publish({ destination: `/app/trip/${tripId}/location`, body: JSON.stringify(position) });
      last.current = Date.now();
    } catch { /* bağlantı o anda koptu: sıradaki konum gider */ }
  }, [tripId, position]);
}
