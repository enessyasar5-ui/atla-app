import { useCallback, useEffect, useState } from 'react';
import type { DriverPassengerIntent } from '../../types/api';
import { listen } from './topic';

const MOST = 6;

/** Sürücü: sürüş sırasında rotasının yakınında bekleyen yolcular. `onNew` her çizimde değişmemeli, yoksa liste baştan başlar. */
export function useNearbyPassengers(driverId: number | null, hasActiveTrip: boolean, onNew: () => void) {
  const [intents, setIntents] = useState<DriverPassengerIntent[]>([]);

  useEffect(() => {
    if (!driverId || !hasActiveTrip) return undefined;
    const stop = listen<DriverPassengerIntent>(`/topic/driver/${driverId}/passenger-intents`, (intent) => {
      navigator.vibrate?.([40, 70, 40]);
      onNew();
      setIntents((prev) => (
        prev.some((p) => p.intentId === intent.intentId) ? prev : [intent, ...prev].slice(0, MOST)
      ));
    });
    return () => {
      stop();
      setIntents([]);
    };
  }, [driverId, hasActiveTrip, onNew]);

  const removeIntent = useCallback((intentId: number) => {
    setIntents((prev) => prev.filter((i) => i.intentId !== intentId));
  }, []);

  return { intents, removeIntent };
}
