import { useRef, useState } from 'react';
import { reverseGeocode } from '../../lib/api';
import { coordinateText, type LatLng } from '../../lib/geo';
import { useT } from '../../lib/i18n';
import type { PlaceSuggestion } from '../../types/api';
import { defaultCommutePickerCenter, type DriverCommuteLocation, type DriverCommuteTarget } from '../commute';
import { PinMap } from '../map';
import { useAddressSearch } from './use-address-search';

/** A window to choose the home or the work place. It saves nothing: "Kaydet" gives the place to `onSave`. */
export function DriverCommuteLocationPicker({ target, initialLocation, onCancel, onSave, saving, error }: {
  target: DriverCommuteTarget;
  initialLocation: DriverCommuteLocation | null;
  onCancel: () => void;
  onSave: (location: DriverCommuteLocation) => void;
  saving: boolean;
  /** Why the last save failed. The window covers the page, so it must say it itself. */
  error?: string | null;
}) {
  const t = useT();
  const title = target === 'home' ? t('Ev konumu') : t('İş konumu');
  const [place, setPlace] = useState<DriverCommuteLocation>(() => initialLocation ?? { ...defaultCommutePickerCenter, address: title });
  const [status, setStatus] = useState(t('Adres ara ya da haritada pini sürükle.'));
  // Can it be saved? A pin in the middle of the city was chosen by nobody, and the place of a new address comes a moment later.
  const [ready, setReady] = useState(initialLocation !== null);
  const [closeUp, setCloseUp] = useState<{ zoom: number } | null>(null);
  // Every choice gets a number. An answer that comes late belongs to an old number and is thrown away.
  const choice = useRef(0);
  const search = useAddressSearch({
    near: place,
    onNothing: () => setStatus(t('Sonuç bulunamadı. Haritadan pin seçebilirsin.')),
    onError: () => setStatus(t('Adres araması şu an çalışmıyor; haritadan pin seç.')),
  });

  function movePin(point: LatLng, how: 'tap' | 'drag') {
    choice.current += 1;
    const mine = choice.current;
    setReady(true);
    setPlace({ ...point, address: coordinateText(point) }); // the address comes later, saving works without it
    setStatus(how === 'tap' ? t('Konum seçildi. Kaydedince en yakın yola oturtulur.') : t('Pin taşındı. Kaydedince en yakın yola oturtulur.'));
    reverseGeocode(point.latitude, point.longitude)
      .then((found) => {
        if (mine === choice.current) setPlace({ ...point, address: found.address || coordinateText(point), placeId: found.placeId || undefined });
      })
      .catch(() => undefined);
  }

  function chooseAddress(suggestion: PlaceSuggestion) {
    choice.current += 1;
    const mine = choice.current;
    const before = ready;
    setReady(false);
    search.choose(suggestion)
      .then((found) => {
        if (mine !== choice.current) return;
        setPlace({ latitude: found.latitude, longitude: found.longitude, address: found.address || found.name, placeId: found.placeId });
        setReady(true);
        setCloseUp({ zoom: 16 });
        setStatus(t('Adres seçildi. Gerekirse pini ince ayar için sürükle.'));
      })
      .catch(() => {
        if (mine !== choice.current) return;
        setReady(before);
        setStatus(t('Adresin konumu alınamadı; haritadan pin seç.'));
      });
  }

  return (
    <div className="fixed inset-0 z-50 flex items-end bg-black/35 p-4 backdrop-blur-sm sm:items-center sm:justify-center">
      <div className="w-full max-w-md overflow-hidden rounded-[28px] border border-[var(--kenar)] bg-[var(--kart)] shadow-2xl">
        <div className="relative border-b border-[var(--kenar)] p-4">
          <p className="text-[11px] uppercase tracking-[0.18em] text-[var(--altmetin)]">{target === 'home' ? t('Ev adresi') : t('İş adresi')}</p>
          <h2 className="mt-1 text-lg font-semibold text-[var(--baslik)]">{target === 'home' ? t('Evinin konumunu seç') : t('İşinin konumunu seç')}</h2>
          <input
            value={search.query}
            onChange={(event) => search.type(event.target.value)}
            placeholder={t('Adres veya yer ara')}
            className="mt-3 w-full rounded-[16px] border border-[var(--kenar)] bg-white/60 px-4 py-3 text-sm outline-none"
          />
          {search.suggestions.length > 0 && (
            <ul className="absolute left-4 right-4 top-full z-10 -mt-2 max-h-64 overflow-y-auto rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)] shadow-xl">
              {search.suggestions.map((suggestion) => (
                <li key={suggestion.placeId}>
                  <button
                    type="button"
                    onClick={() => chooseAddress(suggestion)}
                    className="w-full border-b border-[var(--kenar)] px-4 py-2.5 text-left last:border-b-0 hover:bg-white/50"
                  >
                    <p className="text-sm font-semibold text-[var(--baslik)]">{suggestion.primaryText}</p>
                    {suggestion.secondaryText && <p className="text-[11px] text-[var(--altmetin)]">{suggestion.secondaryText}</p>}
                  </button>
                </li>
              ))}
            </ul>
          )}
        </div>
        <PinMap
          point={place}
          kind={target}
          title={title}
          closeUp={closeUp}
          onMove={movePin}
          onBroken={() => setStatus(t('Google Maps yüklenemedi; adres aramasıyla seçebilirsin.'))}
        />
        <div className="space-y-3 p-4">
          <div className="rounded-[16px] border border-[var(--kenar)] bg-white/35 p-3">
            <p className="text-sm font-semibold text-[var(--baslik)]">{place.address}</p>
            <p className="mt-1 text-[11px] text-[var(--altmetin)]">{status}</p>
            {error && <p role="alert" className="mt-1 text-xs font-semibold text-[var(--baslik)]">{error}</p>}
          </div>
          <div className="grid grid-cols-2 gap-2">
            <button type="button" onClick={onCancel} className="rounded-[16px] border border-[var(--kenar)] bg-white/35 px-4 py-3 text-sm font-semibold text-[var(--altmetin)]">
              {t('Vazgeç')}
            </button>
            <button type="button" disabled={saving || !ready} onClick={() => onSave(place)} className="rounded-[16px] bg-[var(--ana)] px-4 py-3 text-sm font-semibold text-[var(--ana-yazi)] disabled:opacity-45">
              {saving ? t('Kaydediliyor') : t('Kaydet')}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
