import { useT } from '../../lib/i18n';
import { metersLabel, minutesLabel, qualityLabel, rejectionLabel } from '../../lib/ride-labels';
import type { RideRequestResponse, RouteMatchResponse } from '../../types/api';

/** Bulunan sürücüler. `requests`: yolcunun bekleyen talepleri (aynı sürücüye ikinci talep gönderilmesin). */
export function MatchList({ matches, requests, selectedId, onSelect, onShow }: {
  matches: RouteMatchResponse[];
  requests: RideRequestResponse[];
  selectedId?: number;
  onSelect: (routeOfferId: number) => void;
  onShow: (match: RouteMatchResponse) => void;
}) {
  const t = useT();
  return (
    <section>
      <p className="mb-2 text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--altmetin)]">{t('Aktif sürücüler')} · {matches.length}</p>
      <div className="space-y-2">
        {matches.map((match) => (
          <article
            key={match.routeOfferId}
            className={`rounded-[16px] border p-3.5 ${match.routeOfferId === selectedId ? 'border-[var(--ana)] bg-[var(--ana)]/6' : 'border-[var(--kenar)] bg-[var(--zemin)]'}`}
          >
            <button type="button" className="w-full text-left" onClick={() => onSelect(match.routeOfferId)}>
              <div className="flex items-start justify-between gap-2">
                <div className="min-w-0">
                  <h3 className="truncate text-sm font-semibold text-[var(--baslik)]">{match.driverName}</h3>
                  <p className="truncate text-[11px] text-[var(--altmetin)]">{match.routeOriginStopName} {'->'} {match.routeDestinationStopName}</p>
                </div>
                <span className={`shrink-0 rounded-full px-2.5 py-0.5 text-[10px] font-semibold ${match.requestable ? 'bg-[var(--ikincil)]/15 text-[var(--ikincil)]' : 'bg-[var(--ana)]/12 text-[var(--ana-metin)]'}`}>
                  {match.requestable ? qualityLabel(match.matchQuality) : rejectionLabel(match.rejectionReason)}
                </span>
              </div>
              {match.meetOthers && (
                <p className="mt-1 text-[11px] text-[var(--altmetin)]">{t('Bu sürücüyle sık gidiyorsun. Farklı sürücülerle de tanış.')}</p>
              )}
              <div className="mt-2 grid grid-cols-3 gap-1.5 text-center text-[11px]">
                <div className="rounded-[10px] bg-[var(--kart)] py-1.5"><p className="text-[var(--altmetin)]">{t('Biniş')}</p><p className="font-semibold text-[var(--baslik)]">{metersLabel(match.pickupWalkMeters)}</p></div>
                <div className="rounded-[10px] bg-[var(--kart)] py-1.5"><p className="text-[var(--altmetin)]">{t('Varış ~')}</p><p className="font-semibold text-[var(--baslik)]">{minutesLabel(match.routeDurationSeconds)}</p></div>
                <div className="rounded-[10px] bg-[var(--kart)] py-1.5"><p className="text-[var(--altmetin)]">{t('Yer')}</p><p className="font-semibold text-[var(--baslik)]">{match.remainingSeats}</p></div>
              </div>
            </button>
            {(() => {
              // Bu sürücüye zaten bekleyen talep var mı? (backend ikinci talebi 400 ile reddeder)
              const alreadyRequested = requests.some((r) => r.routeOfferId === match.routeOfferId);
              return (
                <button
                  type="button"
                  disabled={!match.requestable || alreadyRequested}
                  onClick={() => { onShow(match); }}
                  className={`mt-2.5 w-full rounded-[12px] py-2.5 text-sm font-semibold disabled:opacity-60 ${alreadyRequested
                    ? 'border border-[var(--ikincil)] bg-[var(--ikincil)]/12 text-[var(--ikincil)]'
                    : 'bg-[var(--ana)] text-[var(--ana-yazi)] disabled:bg-[var(--altmetin)]'}`}
                >
                  {alreadyRequested
                    ? t('✓ Talep gönderildi · onay bekleniyor')
                    : match.requestable ? t('Rotayı göster') : t('Talep kapalı')}
                </button>
              );
            })()}
          </article>
        ))}
      </div>
    </section>
  );
}
