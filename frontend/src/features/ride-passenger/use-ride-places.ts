import { useCallback, useState } from 'react';
import type { LatLng } from '../../lib/geo';
import { useAppStore } from '../../store/app-store';
import type { VirtualStopResponse } from '../../types/api';
import { passengerCommuteLocation } from '../commute';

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

/** Yolculuğun iki ucu. Kaydedilen sanal durak telefonda saklanır; biniş yeri başka yere alınınca unutulur. */
export function useRidePlaces() {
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
  const [savedVirtualStop, setSavedVirtualStop] = useState<VirtualStopResponse | null>(() => {
    try {
      const raw = localStorage.getItem('savedVirtualStop');
      return raw ? (JSON.parse(raw) as VirtualStopResponse) : null;
    } catch {
      return null;
    }
  });

  const movePickup = useCallback((point: LatLng) => {
    setPickup(point);
    setSavedVirtualStop(null);
    try { localStorage.removeItem('savedVirtualStop'); } catch { /* yoksay */ }
  }, []);

  const keepStop = useCallback((stop: VirtualStopResponse) => {
    setSavedVirtualStop(stop);
    localStorage.setItem('savedVirtualStop', JSON.stringify(stop));
    setPickup({ latitude: stop.latitude, longitude: stop.longitude });
  }, []);

  return { pickup, destination, savedVirtualStop, movePickup, setDestination, keepStop };
}
