import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../../lib/api';
import { useT } from '../../lib/i18n';

/** Uygulamanın kişiye haberleri (docs/features/README.md → notices). Okunmamış yoksa hiç görünmez. */
type Notice = { id: number; kind: string; title: string; body: string; createdAt: string; read: boolean };

export function NoticesCard() {
  const t = useT();
  const client = useQueryClient();
  const query = useQuery({ queryKey: ['notices'], queryFn: async () => (await api.get<Notice[]>('/api/notices')).data });
  const read = useMutation({
    mutationFn: async () => api.post('/api/notices/read'),
    onSuccess: () => client.invalidateQueries({ queryKey: ['notices'] }),
  });
  const unread = (query.data ?? []).filter((notice) => !notice.read);
  if (unread.length === 0) return null;

  return (
    <section aria-label={t('Haberler')} className="space-y-2 rounded-[18px] border border-[var(--ana)]/40 bg-[var(--kart)] p-4">
      <ul className="space-y-2">
        {unread.map((notice) => (
          <li key={notice.id}>
            <p className="text-sm font-semibold text-[var(--baslik)]">{t(notice.title)}</p>
            <p className="text-xs text-[var(--altmetin)]">{t(notice.body)}</p>
          </li>
        ))}
      </ul>
      <button
        type="button"
        disabled={read.isPending}
        onClick={() => read.mutate()}
        className="rounded-[12px] border border-[var(--kenar)] px-3 py-2 text-xs font-semibold text-[var(--baslik)] disabled:opacity-45"
      >
        {t('Okudum')}
      </button>
    </section>
  );
}
