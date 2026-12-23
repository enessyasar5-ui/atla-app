import { DriverTransportView } from '../features/ride-driver';
import { PassengerTransportView } from '../features/ride-passenger';

import { RatingPrompt } from '../features/trip-rating/trip-rating';

import { useAppStore } from '../store/app-store';

export function TransportPage() {
  const mode = useAppStore((state) => state.mode);
  const profile = useAppStore((state) => state.profile);

  // Until the profile is here nobody knows if this is a driver, or where home and work are
  if (!profile) return null;

  return (
    <>
      {/* Puanlanmamış son yolculuk varsa üstte kart (özellik: trip-rating) */}
      <div className="relative z-20 mb-3 empty:hidden"><RatingPrompt /></div>
      {profile.driverStatus === 'APPROVED' ? <DriverTransportView mode={mode} /> : <PassengerTransportView mode={mode} />}
    </>
  );
}
