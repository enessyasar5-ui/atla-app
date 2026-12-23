import { useCallback, useState } from 'react';
import { isSamePoint, type LatLng } from '../../lib/geo';
import { useAppStore } from '../../store/app-store';
import type { VirtualStopResponse } from '../../types/api';
import { passengerCommuteLocation } from '../commute';

const STOP = 'savedVirtualStop';

function readStop(): VirtualStopResponse | null {
  try {
    const stop = JSON.parse(localStorage.getItem(STOP) ?? 'null') as VirtualStopResponse | null;
    return stop?.latitude && stop.longitude ? stop : null;
  } catch {
    return null;
  }
}

function savedPlace(target: 'home' | 'work'): LatLng | null {
  const place = passengerCommuteLocation(useAppStore.getState().profile, target);
  return place && { latitude: place.latitude, longitude: place.longitude };
}

/**
 * Yolculuğun iki ucu. Bilinmeyen uç null'dır, yerine bir yer uydurulmaz.
 * Kaydedilen sanal durak telefonda saklanır; biniş yeri başka yere alınınca unutulur.
 */
export function useRidePlaces(eventPlace: LatLng | null) {
  const [savedVirtualStop, setSavedVirtualStop] = useState<VirtualStopResponse | null>(readStop);
  const [pickup, setPickup] = useState<LatLng | null>(() => (
    savedVirtualStop ? { latitude: savedVirtualStop.latitude, longitude: savedVirtualStop.longitude } : savedPlace('home')
  ));
  const [destination, setDestination] = useState<LatLng | null>(() => eventPlace ?? savedPlace('work'));

  const movePickup = useCallback((point: LatLng) => {
    setPickup(point);
    setSavedVirtualStop(null);
    try { localStorage.removeItem(STOP); } catch { /* yoksay */ }
  }, []);

  const keepStop = useCallback((stop: VirtualStopResponse) => {
    setSavedVirtualStop(stop);
    localStorage.setItem(STOP, JSON.stringify(stop));
    // Aynı yerse aynı kalsın: harita boşuna yeniden çizilmez
    setPickup((prev) => (prev && isSamePoint(prev, stop) ? prev : { latitude: stop.latitude, longitude: stop.longitude }));
  }, []);

  return { pickup, destination, savedVirtualStop, movePickup, setDestination, keepStop };
}
