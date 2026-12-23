import type { LatLng } from '../../lib/geo';
import { useT } from '../../lib/i18n';
import { metersLabel, minutesLabel, stopPointLabel } from '../../lib/ride-labels';
import type { RouteMatchResponse } from '../../types/api';
import { type OwnStopChoice, OwnStopPicker } from '../own-stop/own-stop';

/** Snap onay modu: seçilen eşleşmeyi canlı haritada onayla. */
export function ConfirmMatch({ match, pickup, message, sending, canSend, onOwnStop, onConfirm, onBack }: {
  match: RouteMatchResponse;
  pickup: LatLng;
  message: string | null;
  sending: boolean;
  canSend: boolean;
  /** Her çizimde değişmemeli (useState'in kendi işlevi gibi) */
  onOwnStop: (choice: OwnStopChoice | undefined) => void;
  onConfirm: () => void;
  onBack: () => void;
}) {
  const t = useT();
  return (
    <section className="rounded-[18px] border border-[var(--ana)]/40 bg-[var(--ana)]/6 p-4">
      <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--ana-metin)]">{t('Durağı onayla')}</p>
      <h3 className="mt-1 text-base font-semibold text-[var(--baslik)]">{match.driverName}</h3>
      <p className="text-xs text-[var(--altmetin)]">{match.routeOriginStopName} {'->'} {match.routeDestinationStopName}</p>
      <p className="mt-2 text-xs text-[var(--altmetin)]">
        {t('Biniş ve inişin sürücünün rotasına çekildi — haritada işaretli. Yürüme mesafelerini kontrol et.')}
      </p>
      {(stopPointLabel(match.pickupPointType, match.pickupPointName)
        || stopPointLabel(match.dropoffPointType, match.dropoffPointName)) && (
        <div className="mt-2 space-y-1 text-xs text-[var(--baslik)]">
          {stopPointLabel(match.pickupPointType, match.pickupPointName) && (
            <p><span className="text-[var(--altmetin)]">{t('Biniş')}: </span>{stopPointLabel(match.pickupPointType, match.pickupPointName)}</p>
          )}
          {stopPointLabel(match.dropoffPointType, match.dropoffPointName) && (
            <p><span className="text-[var(--altmetin)]">{t('İniş')}: </span>{stopPointLabel(match.dropoffPointType, match.dropoffPointName)}</p>
          )}
        </div>
      )}
      {match.pickupLatitude != null && match.dropoffLatitude != null && (
        <div className="mt-2 flex gap-2">
          <button
            type="button"
            onClick={() => window.dispatchEvent(new CustomEvent('atla:map-focus', { detail: {
              from: { latitude: match.requestedPickupLatitude, longitude: match.requestedPickupLongitude },
              to: { latitude: match.pickupLatitude as number, longitude: match.pickupLongitude as number },
            } }))}
            className="rounded-full border border-[var(--kenar)] bg-[var(--kart)] px-3 py-1 text-[11px] font-semibold text-[var(--baslik)]"
          >
            {t('Biniş yerini göster')}
          </button>
          <button
            type="button"
            onClick={() => window.dispatchEvent(new CustomEvent('atla:map-focus', { detail: {
              from: { latitude: match.dropoffLatitude as number, longitude: match.dropoffLongitude as number },
              to: { latitude: match.requestedDestinationLatitude, longitude: match.requestedDestinationLongitude },
            } }))}
            className="rounded-full border border-[var(--kenar)] bg-[var(--kart)] px-3 py-1 text-[11px] font-semibold text-[var(--baslik)]"
          >
            {t('İniş yerini göster')}
          </button>
        </div>
      )}
      <div className="mt-3 grid grid-cols-3 gap-2 text-center">
        <div className="rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] p-2">
          <p className="text-[10px] text-[var(--altmetin)]">{match.walkDistanceSource === 'GOOGLE_WALKING' ? t('Binişe yürüyüş') : t('Binişe')}</p>
          <p className="text-sm font-bold text-[var(--baslik)]">{metersLabel(match.pickupWalkMeters)}</p>
        </div>
        <div className="rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] p-2">
          <p className="text-[10px] text-[var(--altmetin)]">{match.walkDistanceSource === 'GOOGLE_WALKING' ? t('İnişten yürüyüş') : t('İnişe')}</p>
          <p className="text-sm font-bold text-[var(--baslik)]">{metersLabel(match.destinationWalkMeters)}</p>
        </div>
        <div className="rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] p-2">
          <p className="text-[10px] text-[var(--altmetin)]">{t('Varış ~')}</p>
          <p className="text-sm font-bold text-[var(--baslik)]">{minutesLabel(match.routeDurationSeconds)}</p>
        </div>
      </div>
      <OwnStopPicker
        key={`${match.routeOfferId}:${pickup.latitude}:${pickup.longitude}`}
        routeOfferId={match.routeOfferId}
        latitude={pickup.latitude}
        longitude={pickup.longitude}
        onChange={onOwnStop}
      />
      <div className="mt-3 grid grid-cols-2 gap-2">
        <button
          type="button"
          disabled={!canSend}
          onClick={onConfirm}
          className="rounded-[14px] bg-[var(--ana)] py-3 text-sm font-semibold text-[var(--ana-yazi)] disabled:opacity-50"
        >
          {sending ? t('Gönderiliyor…') : t('Onayla ve talep gönder')}
        </button>
        <button
          type="button"
          onClick={onBack}
          className="rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] py-3 text-sm font-semibold text-[var(--altmetin)]"
        >
          {t('Vazgeç')}
        </button>
      </div>
      {message && (
        <p className="mt-2 rounded-[12px] border border-[var(--ana)]/30 bg-[var(--kart)] px-3 py-2 text-xs text-[var(--ana-metin)]">{message}</p>
      )}
    </section>
  );
}
