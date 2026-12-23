import { useMutation, useQueryClient } from '@tanstack/react-query';
import { createRideRequest } from '../../lib/api';
import { useT } from '../../lib/i18n';

/** Koltuk talebi gönderir ve sunucunun "hayır"ını yolcunun anlayacağı söze çevirir. */
export function useSeatRequest({ onSent, onAlreadySent, onMessage }: {
  onSent: () => void;
  onAlreadySent: () => void;
  onMessage: (message: string) => void;
}) {
  const t = useT();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: createRideRequest,
    onSuccess: async () => {
      onSent();
      onMessage(t('Talep gönderildi. Sürücü onayını bekliyor.'));
      await queryClient.invalidateQueries({ queryKey: ['transport', 'ride-requests'] });
      await queryClient.invalidateQueries({ queryKey: ['transport', 'driver-routes'] });
    },
    onError: (err: unknown) => {
      const resp = (err as { response?: { status?: number; data?: unknown } })?.response;
      const data = resp?.data;
      const detail = typeof data === 'string' ? data : (data as { message?: string })?.message;
      const reason = detail ?? (err as Error)?.message ?? t('bilinmeyen hata');
      if ((data as { code?: string } | undefined)?.code === 'SUBSCRIPTION_REQUIRED') {
        onMessage(t('Yolculuk istemek için aktif aboneliğin olmalı.'));
        return;
      }
      if (detail?.includes('already have an active ride request')) {
        onAlreadySent();
        onMessage(t('Bu sürücüye zaten talep gönderdin; onayını bekliyorsun. "Taleplerim" bölümünden takip edebilir ya da iptal edebilirsin.'));
        void queryClient.invalidateQueries({ queryKey: ['transport', 'ride-requests'] });
        return;
      }
      onMessage(resp?.status
        ? t('Talep gönderilemedi ({status}): {reason}', { status: resp.status, reason })
        : t('Talep gönderilemedi: {reason}', { reason }));
    },
  });
}
