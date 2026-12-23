import { useCallback, useRef } from 'react';
import { getStompClient } from '../../lib/websocket';

/** Sürücü: canlı konumunu yolculara yayınlar (en fazla ~4 sn'de bir). Yolculuk yoksa hiçbir şey göndermez. */
export function useTripPublisher(publishTripId: number | undefined) {
  const lastPublishRef = useRef(0);

  return useCallback((position: { latitude: number; longitude: number; heading: number | null }) => {
    if (publishTripId && Date.now() - lastPublishRef.current > 4000) {
      lastPublishRef.current = Date.now();
      try {
        const client = getStompClient();
        if (client.connected) {
          client.publish({
            destination: `/app/trip/${publishTripId}/location`,
            body: JSON.stringify({ latitude: position.latitude, longitude: position.longitude, heading: position.heading ?? null }),
          });
        }
      } catch { /* bağlantı yok — yoksay */ }
    }
  }, [publishTripId]);
}
