import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, fetchReservations } from '../../lib/api';
import { useT } from '../../lib/i18n';
import { useFeature } from '../../lib/features';
import type { ReservationResponse } from '../../types/api';

/**
 * Etkinlik rezervasyonu iptali (özellik: reservation-cancel, docs/features/README.md).
 * Kullanıcının bu etkinlikteki aktif rezervasyonunu gösterir; iki adımlı onayla iptal eder.
 */
const ACTIVE = ['PENDING', 'APPROVED', 'AWAITING_PAYMENT', 'CONFIRMED'];

export function ReservationCancelCard({ eventId }: { eventId: number }) {
  const t = useT();
  const enabled = useFeature('reservation-cancel');
  const queryClient = useQueryClient();
  const [confirming, setConfirming] = useState(false);
  const [done, setDone] = useState<ReservationResponse | null>(null);
  const reservations = useQuery({ queryKey: ['reservations'], queryFn: fetchReservations, enabled });
  const active = (reservations.data ?? []).find((item) => item.eventId === eventId && ACTIVE.includes(item.status));

  const cancel = useMutation({
    mutationFn: async (id: number) => (await api.post<ReservationResponse>(`/api/reservations/${id}/cancel`)).data,
    onSuccess: async (result) => {
      setDone(result);
      setConfirming(false);
      await queryClient.invalidateQueries({ queryKey: ['reservations'] });
      await queryClient.invalidateQueries({ queryKey: ['events'] });
    },
  });

  if (!enabled) return null;
  if (done) {
    return (
      <p className="rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)] p-3 text-sm text-[var(--baslik)]">
        {done.refundedAmount && done.refundedAmount > 0
          ? t('Rezervasyon iptal edildi. {amount} TL iade edilecek.', { amount: done.refundedAmount })
          : done.pendingRefundAmount && done.pendingRefundAmount > 0
            ? t('Rezervasyon iptal edildi. {amount} TL iaden bekliyor, henüz gönderilmedi.', { amount: done.pendingRefundAmount })
            : t('Rezervasyon iptal edildi.')}
      </p>
    );
  }
  if (!active) return null;

  return (
    <div className="space-y-2 rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)] p-3">
      <p className="text-sm font-semibold text-[var(--baslik)]">{t('Bu etkinlikte rezervasyonun var')}</p>
      <p className="text-xs text-[var(--altmetin)]">
        {active.freeCancellation
          ? t('Şimdi iptal edersen ücretin tamamı iade edilir.')
          : t('Etkinliğe 24 saatten az kaldı: iptal edebilirsin ama ücret iade edilmez.')}
      </p>
      {confirming ? (
        <div className="flex gap-2">
          <button
            type="button"
            disabled={cancel.isPending}
            onClick={() => cancel.mutate(active.id)}
            className="rounded-[12px] bg-[var(--baslik)] px-3 py-2 text-xs font-semibold text-[var(--kart)] disabled:opacity-45"
          >
            {t('Evet, iptal et')}
          </button>
          <button type="button" onClick={() => setConfirming(false)} className="px-3 py-2 text-xs text-[var(--altmetin)]">
            {t('Vazgeç')}
          </button>
        </div>
      ) : (
        <button
          type="button"
          onClick={() => setConfirming(true)}
          className="rounded-[12px] border border-[var(--kenar)] px-3 py-2 text-xs font-semibold text-[var(--baslik)]"
        >
          {t('Rezervasyonu iptal et')}
        </button>
      )}
      {cancel.isError && <p className="text-xs text-[var(--baslik)]">{t('İptal edilemedi. Tekrar dene.')}</p>}
    </div>
  );
}
