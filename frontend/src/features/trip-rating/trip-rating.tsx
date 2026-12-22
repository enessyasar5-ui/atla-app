import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../../lib/api';
import { useT } from '../../lib/i18n';
import { useFeature } from '../../lib/features';
import { BlockButton } from '../user-block/user-block';

/**
 * Yolculuk sonrası puanlama + şikâyet (özellik: trip-rating, docs/features/README.md).
 * <RatingPrompt/> puanlanmamış son yolculuğu kart olarak gösterir; <ReportForm/> şikâyet formu.
 */

type PendingRating = { rideRequestId: number; rateeId: number; rateeName: string; role: 'DRIVER' | 'PASSENGER' };
type RatingSummary = { userId: number; average: number | null; count: number };

const POSITIVE_TAGS: Record<string, string> = {
  ZAMANINDA: 'Zamanında',
  GUVENLI_SURUS: 'Güvenli sürüş',
  TEMIZ_ARAC: 'Temiz araç',
  KIBAR: 'Kibar',
  SOHBET_IYI: 'İyi sohbet',
};
const NEGATIVE_TAGS: Record<string, string> = {
  GEC_KALDI: 'Geç kaldı',
  HIZLI_SURUS: 'Hızlı sürüş',
  KABA: 'Kaba',
  ARAC_FARKLI: 'Araç farklıydı',
  GELMEDI: 'Gelmedi',
};
export const REPORT_CATEGORIES: Record<string, string> = {
  UNSAFE_DRIVING: 'Güvensiz sürüş',
  NO_SHOW: 'Gelmedi',
  RUDE: 'Kaba davranış',
  DIFFERENT_VEHICLE: 'Araç/kişi farklıydı',
  HARASSMENT: 'Taciz',
  OFF_PLATFORM_PAYMENT: 'Uygulama dışı ödeme istedi',
  OTHER: 'Diğer',
};

export function useMyRating(userId?: number) {
  const enabled = useFeature('trip-rating');
  return useQuery({
    queryKey: ['rating', userId],
    queryFn: async () => (await api.get<RatingSummary>(`/api/ratings/users/${userId}`)).data,
    enabled: enabled && userId != null,
  });
}

export function RatingPrompt() {
  const t = useT();
  const enabled = useFeature('trip-rating');
  const queryClient = useQueryClient();
  const pendingQuery = useQuery({
    queryKey: ['rating', 'pending'],
    queryFn: async () => (await api.get<PendingRating[]>('/api/ratings/pending')).data,
    enabled,
    refetchInterval: 60_000,
  });
  const [score, setScore] = useState(0);
  const [tags, setTags] = useState<string[]>([]);
  const [comment, setComment] = useState('');
  const [reporting, setReporting] = useState(false);
  const [dismissed, setDismissed] = useState<number[]>([]);

  const current = (pendingQuery.data ?? []).find((item) => !dismissed.includes(item.rideRequestId));
  const mutation = useMutation({
    mutationFn: async () => (await api.post('/api/ratings', { rideRequestId: current?.rideRequestId, score, tags, comment })).data,
    onSuccess: async () => {
      setScore(0);
      setTags([]);
      setComment('');
      await queryClient.invalidateQueries({ queryKey: ['rating'] });
    },
  });

  if (!enabled || !current) {
    return null;
  }
  const tagOptions = score >= 4 ? POSITIVE_TAGS : score > 0 ? NEGATIVE_TAGS : {};

  return (
    <section className="rounded-[18px] border border-[var(--kenar)] bg-[var(--kart)] p-4">
      <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-[var(--ana-metin)]">{t('Yolculuğunu puanla')}</p>
      <p className="mt-1 text-sm font-semibold text-[var(--baslik)]">
        {current.role === 'DRIVER' ? t('Sürücün: {name}', { name: current.rateeName }) : t('Yolcun: {name}', { name: current.rateeName })}
      </p>
      <div className="mt-2 flex gap-1" role="radiogroup" aria-label={t('Puan')}>
        {[1, 2, 3, 4, 5].map((value) => (
          <button
            key={value}
            type="button"
            role="radio"
            aria-checked={score === value}
            aria-label={t('{n} yıldız', { n: value })}
            onClick={() => { setScore(value); setTags([]); }}
            className={`text-2xl leading-none ${value <= score ? 'text-[var(--vurgu)]' : 'text-[var(--kenar)]'}`}
          >
            ★
          </button>
        ))}
      </div>
      {score > 0 && (
        <div className="mt-2 flex flex-wrap gap-1.5">
          {Object.entries(tagOptions).map(([key, label]) => {
            const active = tags.includes(key);
            return (
              <button
                key={key}
                type="button"
                onClick={() => setTags((list) => (active ? list.filter((item) => item !== key) : [...list, key]))}
                className={`rounded-full border px-2.5 py-1 text-[11px] font-medium ${active ? 'border-[var(--ana)] bg-[var(--ana)] text-[var(--ana-yazi)]' : 'border-[var(--kenar)] text-[var(--baslik)]'}`}
              >
                {t(label)}
              </button>
            );
          })}
        </div>
      )}
      {score > 0 && (
        <textarea
          value={comment}
          onChange={(event) => setComment(event.target.value.slice(0, 500))}
          placeholder={t('Eklemek istediğin bir şey var mı? (isteğe bağlı)')}
          className="mt-2 h-16 w-full resize-none rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] p-2 text-xs text-[var(--baslik)] outline-none"
        />
      )}
      <div className="mt-3 flex items-center gap-2">
        <button
          type="button"
          disabled={score === 0 || mutation.isPending}
          onClick={() => mutation.mutate()}
          className="rounded-[12px] bg-[var(--ana)] px-4 py-2 text-xs font-semibold text-[var(--ana-yazi)] disabled:opacity-45"
        >
          {t('Gönder')}
        </button>
        <button type="button" onClick={() => setDismissed((list) => [...list, current.rideRequestId])} className="px-2 py-2 text-xs text-[var(--altmetin)]">
          {t('Sonra')}
        </button>
        <button type="button" onClick={() => setReporting((value) => !value)} className="ml-auto px-2 py-2 text-xs font-semibold text-[var(--baslik)] underline">
          {t('Sorun bildir')}
        </button>
      </div>
      {reporting && (
        <>
          <ReportForm reportedUserId={current.rateeId} rideRequestId={current.rideRequestId} onDone={() => setReporting(false)} />
          <BlockButton key={current.rideRequestId} rideRequestId={current.rideRequestId} />
        </>
      )}
    </section>
  );
}

export function ReportForm({ reportedUserId, rideRequestId, onDone }: { reportedUserId: number; rideRequestId?: number; onDone: () => void }) {
  const t = useT();
  const [category, setCategory] = useState('');
  const [description, setDescription] = useState('');
  const [sent, setSent] = useState(false);
  const mutation = useMutation({
    mutationFn: async () => (await api.post('/api/reports', { reportedUserId, rideRequestId, category, description })).data,
    onSuccess: () => setSent(true),
  });

  if (sent) {
    return (
      <p className="mt-3 rounded-[12px] bg-[var(--zemin)] p-3 text-xs text-[var(--baslik)]">
        {t('Bildirimin alındı. Ekibimiz inceleyecek; acil bir durumdaysan 112\'yi ara.')}
        <button type="button" onClick={onDone} className="ml-2 font-semibold underline">{t('Kapat')}</button>
      </p>
    );
  }
  return (
    <div className="mt-3 space-y-2 rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] p-3">
      <select
        value={category}
        onChange={(event) => setCategory(event.target.value)}
        className="h-9 w-full rounded-[10px] border border-[var(--kenar)] bg-[var(--kart)] px-2 text-xs text-[var(--baslik)]"
        aria-label={t('Sorun türü')}
      >
        <option value="">{t('Sorun türünü seç')}</option>
        {Object.entries(REPORT_CATEGORIES).map(([key, label]) => (
          <option key={key} value={key}>{t(label)}</option>
        ))}
      </select>
      <textarea
        value={description}
        onChange={(event) => setDescription(event.target.value.slice(0, 1000))}
        placeholder={t('Ne oldu? (isteğe bağlı)')}
        className="h-16 w-full resize-none rounded-[10px] border border-[var(--kenar)] bg-[var(--kart)] p-2 text-xs text-[var(--baslik)] outline-none"
      />
      <button
        type="button"
        disabled={!category || mutation.isPending}
        onClick={() => mutation.mutate()}
        className="rounded-[10px] bg-[var(--baslik)] px-3 py-1.5 text-xs font-semibold text-[var(--kart)] disabled:opacity-45"
      >
        {t('Bildir')}
      </button>
    </div>
  );
}
