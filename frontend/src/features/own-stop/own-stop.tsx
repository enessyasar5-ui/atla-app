import { useEffect, useState } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import { api, apiError } from '../../lib/api';
import { useT } from '../../lib/i18n';
import { useFeature } from '../../lib/features';

/**
 * Yolcu, uygulamanın bulduğu yerde değil tam işaretlediği noktada binmek isteyebilir (özellik: own-stop).
 * Kararı sunucu verir: yasaksa nedeni yazılır ve itiraz edilebilir, yol belirsizse uyarı onaylanır.
 */
type OwnStopCheck = {
  verdict: 'ALLOWED' | 'DOUBTFUL' | 'FORBIDDEN';
  reason?: 'NO_STOP' | 'FAST_ROAD' | 'UNCLEAR_ROAD' | 'NIGHT_SIDE_STREET' | 'NOT_ON_ROUTE' | null;
};

/** Talebe eklenecek alanlar; null = uygulamanın seçtiği yer. */
export type OwnStopChoice = { ownPickup: true; ownPickupConfirmed: boolean } | null;

const REASON_TEXT: Record<string, string> = {
  NO_STOP: 'Burada araç duramaz: otoyol, rampa, köprü, tünel ya da kavşak.',
  FAST_ROAD: 'Burası hızlı yol. Yalnızca otobüs durağında yolcu alınabilir.',
  NOT_ON_ROUTE: 'Sürücü bu noktadan geçmiyor.',
};

export function OwnStopPicker({ routeOfferId, latitude, longitude, onChange }: {
  routeOfferId: number;
  latitude: number;
  longitude: number;
  /** undefined = seçim henüz geçerli değil, talep gönderilmesin */
  onChange: (choice: OwnStopChoice | undefined) => void;
}) {
  const t = useT();
  const enabled = useFeature('own-stop');
  const [wanted, setWanted] = useState(false);
  const [confirmed, setConfirmed] = useState(false);
  const check = useQuery({
    queryKey: ['own-stop', routeOfferId, latitude, longitude],
    queryFn: async () => (await api.post<OwnStopCheck>(`/api/routes/${routeOfferId}/own-stop`, { latitude, longitude })).data,
    enabled: enabled && wanted,
    retry: false,
  });
  const objection = useMutation({
    mutationFn: async () => (await api.post('/api/stop-objections', { latitude, longitude, reason: check.data?.reason })).data,
  });
  const verdict = wanted ? check.data?.verdict : undefined;

  useEffect(() => {
    if (!wanted) onChange(null);
    else if (verdict === 'ALLOWED') onChange({ ownPickup: true, ownPickupConfirmed: false });
    else if (verdict === 'DOUBTFUL' && confirmed) onChange({ ownPickup: true, ownPickupConfirmed: true });
    else onChange(undefined);
  }, [wanted, verdict, confirmed, onChange]);

  if (!enabled) return null;

  return (
    <div className="mt-3 space-y-2 rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] p-3 text-xs">
      <label className="flex items-center gap-2 font-semibold text-[var(--baslik)]">
        <input
          type="checkbox"
          checked={wanted}
          onChange={(event) => {
            setWanted(event.target.checked);
            setConfirmed(false);
            objection.reset();
          }}
        />
        {t('Tam işaretlediğim yerde bineyim')}
      </label>

      {wanted && check.isFetching && <p className="text-[var(--altmetin)]">{t('Yer kontrol ediliyor…')}</p>}
      {wanted && check.isError && <p role="alert" className="text-[var(--baslik)]">{t('Yer kontrol edilemedi. Tekrar dene.')}</p>}
      {verdict === 'ALLOWED' && <p className="text-[var(--altmetin)]">{t('Burası uygun. Sürücü, yeri senin seçtiğini görür.')}</p>}

      {verdict === 'DOUBTFUL' && (
        <>
          <p className="text-[var(--baslik)]">
            {check.data?.reason === 'NIGHT_SIDE_STREET'
              ? t('Gece ara sokakta beklemek güvenli olmayabilir. Aydınlık ve kalabalık bir yer daha iyi. Yine de burada mı bineceksin?')
              : t('Burası hızlı yol olabilir. Yol kenarında güvenli bir cep ya da yan yol olduğundan emin misin?')}
          </p>
          <label className="flex items-center gap-2 text-[var(--baslik)]">
            <input type="checkbox" checked={confirmed} onChange={(event) => setConfirmed(event.target.checked)} />
            {check.data?.reason === 'NIGHT_SIDE_STREET' ? t('Evet, burada bineceğim') : t('Eminim, araç burada güvenle durabilir')}
          </label>
        </>
      )}

      {verdict === 'FORBIDDEN' && (
        <>
          <p role="alert" className="text-[var(--baslik)]">{t(REASON_TEXT[check.data?.reason ?? 'NO_STOP'])}</p>
          {check.data?.reason !== 'NOT_ON_ROUTE' && (
            objection.isSuccess ? (
              <p className="text-[var(--altmetin)]">{t('Bize ulaştı, inceleyeceğiz. O zamana kadar burası kapalı.')}</p>
            ) : (
              <button
                type="button"
                disabled={objection.isPending}
                onClick={() => objection.mutate()}
                className="rounded-full border border-[var(--kenar)] bg-[var(--kart)] px-3 py-1.5 font-semibold text-[var(--baslik)] disabled:opacity-50"
              >
                {t('Hata olduğunu düşünüyor musunuz?')}
              </button>
            )
          )}
          {objection.isError && (
            <p role="alert" className="text-[var(--baslik)]">
              {apiError(objection.error).code === 'TOO_MANY_OBJECTIONS'
                ? t('Bugünlük bildirim hakkın doldu.')
                : t('Bildirim gönderilemedi. Tekrar dene.')}
            </p>
          )}
        </>
      )}
    </div>
  );
}

/** Sürücüye: biniş yerini yolcu seçti. */
export function OwnStopNote({ ownPickup }: { ownPickup?: string | null }) {
  const t = useT();
  if (!ownPickup) return null;
  return (
    <p className="mt-1 text-[11px] font-semibold text-[var(--baslik)]">
      {ownPickup === 'DOUBTFUL'
        ? t('Durağı yolcu kendisi seçti. Hızlı yol olabilir: güvenle duramayacaksan reddet.')
        : t('Durağı yolcu kendisi seçti.')}
    </p>
  );
}
