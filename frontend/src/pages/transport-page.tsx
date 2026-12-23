import { DriverTransportView } from '../features/ride-driver';
import { PassengerTransportView } from '../features/ride-passenger';

import { RatingPrompt } from '../features/trip-rating/trip-rating';

import { useAppStore } from '../store/app-store';

export function TransportPage() {
  const mode = useAppStore((state) => state.mode);
  const profile = useAppStore((state) => state.profile);
  const isApprovedDriver = profile?.driverStatus === 'APPROVED';

  return (
    <>
      {/* Puanlanmamış son yolculuk varsa üstte kart (özellik: trip-rating) */}
      <div className="relative z-20 mb-3 empty:hidden"><RatingPrompt /></div>
      {isApprovedDriver ? <DriverTransportView mode={mode} /> : <PassengerTransportView mode={mode} />}
    </>
  );
}
