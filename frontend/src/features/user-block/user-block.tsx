import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../../lib/api';
import { useT } from '../../lib/i18n';
import { useFeature } from '../../lib/features';

/** Bir daha aynı kişiyle eşleşmemek (özellik: user-block, docs/features/README.md). */
type BlockedPerson = { id: number; firstName: string; since: string };

export function BlockButton({ rideRequestId, onDone }: { rideRequestId: number; onDone?: () => void }) {
  const t = useT();
  const enabled = useFeature('user-block');
  const queryClient = useQueryClient();
  const [asking, setAsking] = useState(false);
  const block = useMutation({
    mutationFn: async () => (await api.post<BlockedPerson>('/api/blocks', { rideRequestId })).data,
    onSuccess: async () => {
      setAsking(false);
      await queryClient.invalidateQueries({ queryKey: ['blocks'] });
    },
  });

  if (!enabled) return null;
  if (block.isSuccess) {
    return (
      <p role="status" className="mt-3 rounded-[12px] bg-[var(--zemin)] p-3 text-xs text-[var(--baslik)]">
        {t('{name} ile bir daha eşleşmeyeceksin. Profilinden geri alabilirsin.', { name: block.data.firstName })}
        {onDone && <button type="button" onClick={onDone} className="ml-2 font-semibold underline">{t('Kapat')}</button>}
      </p>
    );
  }
  if (!asking) {
    return (
      <button type="button" onClick={() => setAsking(true)} className="mt-2 py-2 text-xs font-semibold text-[var(--baslik)] underline">
        {t('Bir daha eşleşmeyelim')}
      </button>
    );
  }
  return (
    <div className="mt-3 space-y-2 rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] p-3">
      <p className="text-xs text-[var(--baslik)]">
        {t('Birbirinizi artık önerilerde görmezsiniz. Ona haber vermeyiz. Onaylı bir yolculuğunuz varsa ayrıca iptal etmelisin.')}
      </p>
      {block.isError && <p role="alert" className="text-xs text-[var(--baslik)]">{t('Olmadı. Tekrar dene.')}</p>}
      <div className="flex gap-2">
        <button
          type="button"
          disabled={block.isPending}
          onClick={() => block.mutate()}
          className="rounded-[10px] bg-[var(--baslik)] px-3 py-1.5 text-xs font-semibold text-[var(--kart)] disabled:opacity-45"
        >
          {t('Engelle')}
        </button>
        <button type="button" onClick={() => setAsking(false)} className="px-2 py-1.5 text-xs text-[var(--altmetin)]">{t('Vazgeç')}</button>
      </div>
    </div>
  );
}

export function BlockedPeopleCard() {
  const t = useT();
  const enabled = useFeature('user-block');
  const queryClient = useQueryClient();
  const people = useQuery({
    queryKey: ['blocks'],
    queryFn: async () => (await api.get<BlockedPerson[]>('/api/blocks')).data,
    enabled,
  });
  const unblock = useMutation({
    mutationFn: async (id: number) => api.delete(`/api/blocks/${id}`),
    onSuccess: async () => queryClient.invalidateQueries({ queryKey: ['blocks'] }),
  });

  if (!enabled || !people.data?.length) return null;
  return (
    <section className="space-y-2 rounded-[18px] border border-[var(--kenar)] bg-[var(--kart)] p-4">
      <p className="text-sm font-semibold text-[var(--baslik)]">{t('Engellediğin kişiler')}</p>
      <ul className="space-y-1">
        {people.data.map((person) => (
          <li key={person.id} className="flex items-center justify-between text-xs text-[var(--baslik)]">
            {person.firstName}
            <button type="button" disabled={unblock.isPending} onClick={() => unblock.mutate(person.id)} className="py-2 font-semibold underline">
              {t('Engeli kaldır')}
            </button>
          </li>
        ))}
      </ul>
    </section>
  );
}
