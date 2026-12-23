import { useMutation } from '@tanstack/react-query';
import { useState } from 'react';
import { matchRoutes } from '../../lib/api';
import { isSameCoordinate, type LatLng } from '../../lib/geo';
import { useT } from '../../lib/i18n';
import type { RouteMatchPayload } from '../../types/api';

/** Sürücü araması. Sonuçlar yalnızca arandıkları iki nokta için geçerlidir; nokta değişince liste boşalır. */
export function useDriverSearch({ onSelect, onMessage }: {
  onSelect: (routeOfferId: number | null) => void;
  onMessage: (message: string) => void;
}) {
  const t = useT();
  const [matchedPickup, setMatchedPickup] = useState<LatLng | null>(null);
  const [matchedDestination, setMatchedDestination] = useState<LatLng | null>(null);

  const matchMutation = useMutation({
    mutationFn: matchRoutes,
    onSuccess: (matches) => {
      const firstRequestable = matches.find((match) => match.requestable);
      onSelect(firstRequestable?.routeOfferId ?? matches[0]?.routeOfferId ?? null);
      onMessage(matches.length > 0
        ? t('Aktif sürücüler ölçüldü. Her kartta binişe ve hedefe kalan mesafe görünür.')
        : t('Bu hedef için aktif sürücü bulunamadı.'));
    },
    // Eskiden hata sessizdi: bağlantı koptuğunda liste boş kalıyor, yolcu "sürücü yok" sanıyordu.
    onError: (err: unknown) => {
      const status = (err as { response?: { status?: number } })?.response?.status;
      onMessage(status
        ? t('Sürücüler aranamadı (hata {status}). Tekrar dene.', { status })
        : t('Sunucuya ulaşılamadı. İnternet bağlantını kontrol edip tekrar dene.'));
    },
  });

  function search(from: LatLng, to: LatLng, context: RouteMatchPayload['context'], walkRadius: number) {
    setMatchedPickup(from);
    setMatchedDestination(to);
    matchMutation.mutate({
      context,
      pickupLatitude: from.latitude,
      pickupLongitude: from.longitude,
      destinationLatitude: to.latitude,
      destinationLongitude: to.longitude,
      requestedSeats: 1,
      maxPickupWalkMeters: walkRadius,
      maxDestinationWalkMeters: walkRadius,
    });
  }

  function forget() {
    setMatchedPickup(null);
    setMatchedDestination(null);
  }

  function matchesFor(pickup: LatLng | null, destination: LatLng | null) {
    const matchesAreFresh = Boolean(matchedPickup && matchedDestination && pickup && destination
      && isSameCoordinate(matchedPickup, pickup)
      && isSameCoordinate(matchedDestination, destination));
    return matchesAreFresh ? matchMutation.data ?? [] : [];
  }

  return { search, forget, matchesFor, searching: matchMutation.isPending };
}
