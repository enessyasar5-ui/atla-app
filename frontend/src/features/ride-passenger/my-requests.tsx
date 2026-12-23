import { useT } from '../../lib/i18n';
import { metersLabel } from '../../lib/ride-labels';
import type { RideRequestResponse } from '../../types/api';
import { canCancelRideRequest } from './requests';

/** Taleplerim: gönderilen, yanıt bekleyen talepler. Her zaman görünür. */
export function MyRequests({ requests, hasAccepted, cancelling, onCancel }: {
  requests: RideRequestResponse[];
  hasAccepted: boolean;
  cancelling: boolean;
  onCancel: (requestId: number) => void;
}) {
  const t = useT();
  return (
    <section>
      <p className="mb-2 text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--altmetin)]">
        {t('Taleplerim')}{requests.length > 0 ? ` · ${requests.length}` : ''}
      </p>
      {requests.length === 0 ? (
        <p className="rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] px-3 py-3 text-xs text-[var(--altmetin)]">
          {hasAccepted ? t('Başka bekleyen talep yok.') : t('Henüz gönderdiğin talep yok.')}
        </p>
      ) : (
        <div className="space-y-2">
          {requests.slice(0, 4).map((request) => (
            <article key={request.id} className="rounded-[14px] border border-[var(--kenar)] bg-[var(--zemin)] p-3">
              <div className="flex items-center justify-between gap-2">
                <div className="min-w-0">
                  <p className="truncate text-sm font-semibold text-[var(--baslik)]">{request.driverName}</p>
                  <p className="truncate text-[11px] text-[var(--altmetin)]">{t('Biniş {pickup} · Hedef {dest}', { pickup: metersLabel(request.pickupWalkMeters), dest: metersLabel(request.destinationWalkMeters) })}</p>
                </div>
                <span className="shrink-0 rounded-full bg-[var(--kart)] px-2.5 py-0.5 text-[10px] font-semibold text-[var(--altmetin)]">{t('Onay bekliyor')}</span>
              </div>
              {canCancelRideRequest(request) && (
                <button
                  type="button"
                  disabled={cancelling}
                  onClick={() => onCancel(request.id)}
                  className="mt-2 w-full rounded-[12px] border border-red-200 bg-red-50 py-2 text-xs font-semibold text-red-700 disabled:opacity-45"
                >
                  {t('Talebi iptal et')}
                </button>
              )}
            </article>
          ))}
        </div>
      )}
    </section>
  );
}
