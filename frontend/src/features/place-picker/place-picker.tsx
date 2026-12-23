import { useCallback, useEffect, useRef, useState } from 'react';
import { fetchPlace, reverseGeocode, searchPlaces } from '../../lib/api';
import { BRAND } from '../../lib/brand';
import { isSameCoordinate, type LatLng } from '../../lib/geo';
import { useT } from '../../lib/i18n';
import { type PlaceSuggestion } from '../../types/api';
import { defaultCommutePickerCenter, type DriverCommuteLocation, type DriverCommuteTarget } from '../commute';
import { googlePoint, loadGoogleMapsScript } from '../map';

/** Google Places oturum anahtarı (rastgele UUID) */
function newPlacesSessionToken() {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

export function DriverCommuteLocationPicker({
  target,
  initialLocation,
  onCancel,
  onSave,
  saving,
}: {
  target: DriverCommuteTarget;
  initialLocation: DriverCommuteLocation | null;
  onCancel: () => void;
  onSave: (location: DriverCommuteLocation) => void;
  saving: boolean;
}) {
  const t = useT();
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<any>(null);
  const markerRef = useRef<any>(null);
  const fallbackAddress = target === 'home' ? t('Ev konumu') : t('Is konumu');
  const [selectedLocation, setSelectedLocation] = useState<DriverCommuteLocation>(
    () => initialLocation ?? { ...defaultCommutePickerCenter, address: fallbackAddress },
  );
  const [status, setStatus] = useState(t('Adres ara ya da haritada pini sürükle.'));
  const [query, setQuery] = useState('');
  const [suggestions, setSuggestions] = useState<PlaceSuggestion[]>([]);
  // Google aynı arama oturumundaki istekleri tek oturum sayıp ucuz faturalar:
  // yazmaya başla → öneri seç arası aynı token, seçince yenilenir.
  const sessionTokenRef = useRef(newPlacesSessionToken());
  const selectedRef = useRef(selectedLocation);
  selectedRef.current = selectedLocation;

  // Pin/tıklama sonrası konum: koordinatı hemen al, adresi backend'den sonradan doldur.
  const applyPoint = useCallback((point: LatLng, pan: boolean) => {
    setSelectedLocation({ ...point, address: `${point.latitude.toFixed(5)}, ${point.longitude.toFixed(5)}` });
    markerRef.current?.setPosition(googlePoint(point));
    if (pan) mapRef.current?.panTo(googlePoint(point));
    reverseGeocode(point.latitude, point.longitude)
      .then((place) => {
        // Bu arada kullanıcı pini yine oynattıysa eski cevabı yazma
        if (isSameCoordinate(selectedRef.current, point)) {
          setSelectedLocation({ ...point, address: place.address || selectedRef.current.address, placeId: place.placeId || undefined });
        }
      })
      .catch(() => { /* adres bulunamadı: koordinat metni kalır, kayıt yine çalışır */ });
  }, []);

  // Harita YALNIZ BİR KEZ kurulur. (Eski sürüm her pin hareketinde haritayı ve arama
  // kutusunu yeniden kuruyordu → arama kutusuna üst üste dinleyici biniyor, ev/iş karışıyordu.)
  useEffect(() => {
    let cancelled = false;
    const listeners: { remove: () => void }[] = [];

    loadGoogleMapsScript()
      .then(() => {
        if (cancelled || !containerRef.current || !window.google?.maps?.Map) return;
        const g = window.google.maps;
        const start = googlePoint(selectedRef.current);
        const map = new g.Map(containerRef.current, {
          center: start,
          zoom: 15,
          disableDefaultUI: true,
          gestureHandling: 'greedy',
          clickableIcons: false,
          backgroundColor: BRAND.haritaZemin,
        });
        mapRef.current = map;
        markerRef.current = new g.Marker({
          map,
          draggable: true,
          position: start,
          title: fallbackAddress,
          icon: {
            path: g.SymbolPath.CIRCLE,
            fillColor: target === 'home' ? BRAND.amber : BRAND.ana,
            fillOpacity: 1,
            strokeColor: '#ffffff',
            strokeWeight: 3,
            scale: 13,
          },
        });
        listeners.push(map.addListener('click', (event: any) => {
          if (!event.latLng) return;
          applyPoint({ latitude: event.latLng.lat(), longitude: event.latLng.lng() }, true);
          setStatus(t('Konum seçildi. Kaydedince en yakın yola oturtulur.'));
        }));
        listeners.push(markerRef.current.addListener('dragend', (event: any) => {
          if (!event.latLng) return;
          applyPoint({ latitude: event.latLng.lat(), longitude: event.latLng.lng() }, false);
          setStatus(t('Pin taşındı. Kaydedince en yakın yola oturtulur.'));
        }));
      })
      .catch(() => setStatus(t('Google Maps yüklenemedi; adres aramasıyla seçebilirsin.')));

    return () => {
      cancelled = true;
      listeners.forEach((l) => l.remove());
      markerRef.current?.setMap(null);
      markerRef.current = null;
      mapRef.current = null;
    };
  }, [target]); // eslint-disable-line react-hooks/exhaustive-deps

  // Yazdıkça öneri getir (300 ms bekleyerek — her tuşta Google'a gitmesin)
  useEffect(() => {
    const text = query.trim();
    if (text.length < 2) {
      setSuggestions([]);
      return;
    }
    let cancelled = false;
    const timer = window.setTimeout(() => {
      searchPlaces(text, sessionTokenRef.current, selectedRef.current)
        .then((items) => {
          if (cancelled) return;
          setSuggestions(items);
          if (items.length === 0) setStatus(t('Sonuç bulunamadı. Haritadan pin seçebilirsin.'));
        })
        .catch(() => {
          if (!cancelled) setStatus(t('Adres araması şu an çalışmıyor; haritadan pin seç.'));
        });
    }, 300);
    return () => { cancelled = true; window.clearTimeout(timer); };
  }, [query, t]);

  function handlePickSuggestion(suggestion: PlaceSuggestion) {
    setSuggestions([]);
    setQuery(suggestion.primaryText);
    fetchPlace(suggestion.placeId, sessionTokenRef.current)
      .then((place) => {
        const point = { latitude: place.latitude, longitude: place.longitude };
        setSelectedLocation({ ...point, address: place.address || place.name, placeId: place.placeId });
        markerRef.current?.setPosition(googlePoint(point));
        mapRef.current?.panTo(googlePoint(point));
        mapRef.current?.setZoom(16);
        setStatus(t('Adres seçildi. Gerekirse pini ince ayar için sürükle.'));
      })
      .catch(() => setStatus(t('Adresin konumu alınamadı; haritadan pin seç.')))
      .finally(() => { sessionTokenRef.current = newPlacesSessionToken(); });
  }

  return (
    <div className="fixed inset-0 z-50 flex items-end bg-black/35 p-4 backdrop-blur-sm sm:items-center sm:justify-center">
      <div className="w-full max-w-md overflow-hidden rounded-[28px] border border-[var(--kenar)] bg-[var(--kart)] shadow-2xl">
        <div className="relative border-b border-[var(--kenar)] p-4">
          <p className="text-[11px] uppercase tracking-[0.18em] text-[var(--altmetin)]">
            {target === 'home' ? t('Ev adresi') : t('Is adresi')}
          </p>
          <h2 className="mt-1 text-lg font-semibold text-[var(--baslik)]">
            {target === 'home' ? t('Evinin konumunu seç') : t('İşinin konumunu seç')}
          </h2>
          <input
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder={t('Adres veya yer ara')}
            className="mt-3 w-full rounded-[16px] border border-[var(--kenar)] bg-white/60 px-4 py-3 text-sm outline-none"
          />
          {suggestions.length > 0 && (
            <ul className="absolute left-4 right-4 top-full z-10 -mt-2 max-h-64 overflow-y-auto rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)] shadow-xl">
              {suggestions.map((suggestion) => (
                <li key={suggestion.placeId}>
                  <button
                    type="button"
                    onClick={() => handlePickSuggestion(suggestion)}
                    className="w-full border-b border-[var(--kenar)] px-4 py-2.5 text-left last:border-b-0 hover:bg-white/50"
                  >
                    <p className="text-sm font-semibold text-[var(--baslik)]">{suggestion.primaryText}</p>
                    {suggestion.secondaryText && (
                      <p className="text-[11px] text-[var(--altmetin)]">{suggestion.secondaryText}</p>
                    )}
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
        <div ref={containerRef} className="h-[330px] w-full bg-[var(--kart)]" />
        <div className="space-y-3 p-4">
          <div className="rounded-[16px] border border-[var(--kenar)] bg-white/35 p-3">
            <p className="text-sm font-semibold text-[var(--baslik)]">{selectedLocation.address}</p>
            <p className="mt-1 text-[11px] text-[var(--altmetin)]">{status}</p>
          </div>
          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={onCancel}
              className="rounded-[16px] border border-[var(--kenar)] bg-white/35 px-4 py-3 text-sm font-semibold text-[var(--altmetin)]"
            >
              {t('Vazgec')}
            </button>
            <button
              type="button"
              disabled={saving}
              onClick={() => onSave(selectedLocation)}
              className="rounded-[16px] bg-[var(--ana)] px-4 py-3 text-sm font-semibold text-[var(--ana-yazi)] disabled:opacity-45"
            >
              {saving ? t('Kaydediliyor') : t('Kaydet')}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
