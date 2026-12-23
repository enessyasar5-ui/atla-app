import { useEffect, useState } from 'react';
import type { LatLng } from '../../lib/geo';
import { listen } from './topic';

type Position = { latitude: number; longitude: number; offRoute?: boolean };

/** Yolcu: kabul edilmiş yolculuğundaki sürücünün canlı konumu. Yolculuk yoksa (null) dinlemez. */
export function useDriverLocation(tripId: number | null): { driverLocation: LatLng | null; driverOffRoute: boolean } {
  const [last, setLast] = useState<{ tripId: number; driverLocation: LatLng; driverOffRoute: boolean } | null>(null);

  useEffect(() => {
    if (!tripId) return undefined;
    return listen<Position>(`/topic/trip/${tripId}/location`, ({ latitude, longitude, offRoute }) => {
      setLast({ tripId, driverLocation: { latitude, longitude }, driverOffRoute: offRoute === true });
    });
  }, [tripId]);

  // Biten yolculuğun son konumu gösterilmez
  return last && last.tripId === tripId ? last : { driverLocation: null, driverOffRoute: false };
}
