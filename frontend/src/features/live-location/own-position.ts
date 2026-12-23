import { useEffect, useState } from 'react';

export type OwnPosition = { latitude: number; longitude: number; heading: number | null };

/** Telefonun kendi konumu. Haritaya bağlı değildir: harita yüklenmese de yolcular aracı görmeye devam eder. */
export function useOwnPosition(): OwnPosition | null {
  const [position, setPosition] = useState<OwnPosition | null>(null);

  useEffect(() => {
    if (!navigator.geolocation) return undefined;
    const watch = navigator.geolocation.watchPosition(
      ({ coords }) => setPosition({ latitude: coords.latitude, longitude: coords.longitude, heading: coords.heading ?? null }),
      () => { /* izin yok ya da konum alınamadı: ekran konumsuz çalışır */ },
      { enableHighAccuracy: true, maximumAge: 5000, timeout: 12000 },
    );
    return () => navigator.geolocation.clearWatch(watch);
  }, []);

  return position;
}
