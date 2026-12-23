import { useMutation, useQueryClient } from '@tanstack/react-query';
import { confirmBoarding } from '../../lib/api';
import { useT } from '../../lib/i18n';
import { cssColorFor } from '../../lib/ride-labels';
import type { RideRequestResponse } from '../../types/api';
import { PassengerBoardingPin } from '../boarding-pin/boarding-pin';
import { SafetyActions } from '../trip-safety/trip-safety';
import { canCancelRideRequest } from './requests';

/** Kabul edilen talep (sadeleştirilmiş): biniş/iniş + araç + biniş kodu. */
export function AcceptedRide({ request, offRoute, cancelling, cancelFailed, onCancel }: {
  request: RideRequestResponse;
  /** Sürücü planlanan yoldan ayrıldı */
  offRoute: boolean;
  cancelling: boolean;
  cancelFailed: boolean;
  onCancel: (requestId: number) => void;
}) {
  const t = useT();
  const queryClient = useQueryClient();
  const boardingMutation = useMutation({
    mutationFn: (requestId: number) => confirmBoarding(requestId),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['transport'] });
    },
  });

  return (
    <section className="rounded-[18px] border border-[var(--ikincil)]/40 bg-[var(--ikincil)]/8 p-4">
      <div className="flex items-center gap-2">
        <span className="h-2 w-2 animate-pulse rounded-full bg-[var(--ikincil)]" />
        <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--ikincil)]">{t('Sürücü kabul etti')}</p>
      </div>
      <div className="mt-3 space-y-2">
        <div className="flex items-center gap-2.5">
          <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-[var(--ana)] text-[13px] leading-none" title={t('Biniş')}>📍</span>
          <p className="truncate text-sm font-semibold text-[var(--baslik)]">{request.originStopName}</p>
        </div>
        <div className="flex items-center gap-2.5">
          <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-[var(--ikincil)] text-[13px] leading-none" title={t('Hedef')}>🏁</span>
          <p className="truncate text-sm font-semibold text-[var(--baslik)]">{request.destinationStopName}</p>
        </div>
      </div>
      <div className="mt-3 flex items-center justify-between rounded-[14px] border border-[var(--kenar)] bg-[var(--kart)] px-3.5 py-3">
        <div className="min-w-0">
          <p className="truncate text-sm font-semibold text-[var(--baslik)]">
            {request.driverVehicleBrandModel ?? request.driverVehicleType ?? request.driverName}
          </p>
          <p className="mt-0.5 flex items-center gap-1.5 text-[11px] text-[var(--altmetin)]">
            {request.driverVehicleColor && (
              <>
                <span className="inline-block h-2.5 w-2.5 rounded-full border border-[var(--kenar)]" style={{ backgroundColor: cssColorFor(request.driverVehicleColor) }} />
                {request.driverVehicleColor}
                <span className="text-[var(--kenar)]">·</span>
              </>
            )}
            {request.driverName}
          </p>
        </div>
        {request.driverPlateNumber && (
          <span className="shrink-0 rounded-[8px] border-2 border-[var(--baslik)] bg-white px-2.5 py-1 text-sm font-bold tracking-wider text-[var(--baslik)]">
            {request.driverPlateNumber}
          </span>
        )}
      </div>
      {request.status === 'APPROVED' && request.activeTripId && (
        request.passengerBoarded ? (
          <p className="mt-2.5 rounded-[14px] border border-[var(--ikincil)]/40 bg-[var(--ikincil)]/12 py-2.5 text-center text-sm font-semibold text-[var(--ikincil)]">
            {t('Biniş onaylandı ✓')}
          </p>
        ) : request.boardingPinRequired ? (
          request.boardingPin ? <PassengerBoardingPin pin={request.boardingPin} /> : null
        ) : (
          <button
            type="button"
            disabled={boardingMutation.isPending}
            onClick={() => boardingMutation.mutate(request.id)}
            className="mt-2.5 w-full rounded-[14px] bg-[var(--ana)] py-3 text-sm font-bold text-[var(--ana-yazi)] disabled:opacity-45"
          >
            {t('Araca bindim')}
          </button>
        )
      )}
      {(boardingMutation.isError || cancelFailed) && (
        <p role="alert" className="mt-2.5 text-center text-xs font-semibold text-[var(--baslik)]">
          {cancelFailed ? t('Talep iptal edilemedi. Tekrar dene.') : t('Biniş onaylanamadı. Yolculuk başlamış olmalı.')}
        </p>
      )}
      {offRoute && (
        <p role="alert" className="mt-2.5 rounded-[12px] border border-[var(--vurgu)] bg-[var(--zemin)] p-3 text-xs text-[var(--baslik)]">
          {request.passengerBoarded
            ? t("Araç planlanan yoldan ayrıldı. Bir sorun varsa yolculuğunu paylaş ya da 112'yi ara.")
            : t('Sürücün planlanan yolda değil, gecikebilir.')}
        </p>
      )}
      {request.status === 'APPROVED' && <SafetyActions rideRequestId={request.id} />}
      {canCancelRideRequest(request) && (
        <button
          type="button"
          disabled={cancelling}
          onClick={() => onCancel(request.id)}
          className="mt-2.5 w-full rounded-[14px] border border-red-200 bg-red-50 py-2.5 text-sm font-semibold text-red-700 disabled:opacity-45"
        >
          {t('Yolculuğu iptal et')}
        </button>
      )}
    </section>
  );
}
