import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { api, apiError } from '../../lib/api';
import { useT } from '../../lib/i18n';
import { useFeature } from '../../lib/features';

/** Davet koduyla şirkete katıl (özellik: company-invite, docs/features/README.md). */
const ERROR_TEXT: Record<string, string> = {
  INVITE_INVALID: 'Kod geçersiz, süresi dolmuş ya da kullanım hakkı bitmiş.',
  ALREADY_MEMBER: 'Zaten bir şirketin üyesisin.',
  TOO_MANY_ATTEMPTS: 'Çok fazla deneme. Biraz sonra tekrar dene.',
};

export function CompanyJoinCard({ companyName }: { companyName?: string | null }) {
  const t = useT();
  const enabled = useFeature('company-invite');
  const queryClient = useQueryClient();
  const [code, setCode] = useState('');
  const join = useMutation({
    mutationFn: async () => (await api.post<{ id: number; name: string }>('/api/company/join', { code })).data,
    onSuccess: async () => {
      setCode('');
      await queryClient.invalidateQueries({ queryKey: ['profile'] });
    },
  });

  if (!enabled) return null;
  const joined = join.data?.name;
  if (companyName && !joined) return null;
  const errorCode = join.isError ? apiError(join.error).code : undefined;

  return (
    <section className="space-y-2 rounded-[18px] border border-[var(--kenar)] bg-[var(--kart)] p-4">
      <p className="text-sm font-semibold text-[var(--baslik)]">{t('Şirketine katıl')}</p>
      {joined ? (
        <p className="text-xs text-[var(--altmetin)]">{t('{sirket} şirketine katıldın.', { sirket: joined })}</p>
      ) : (
        <>
          <p className="text-xs text-[var(--altmetin)]">{t('Şirketinin verdiği 8 karakterlik kodu yaz.')}</p>
          <form
            className="flex items-center gap-2"
            onSubmit={(event) => {
              event.preventDefault();
              if (code.trim()) join.mutate();
            }}
          >
            <input
              value={code}
              onChange={(event) => setCode(event.target.value.toUpperCase())}
              aria-label={t('Şirket davet kodu')}
              autoComplete="off"
              maxLength={12}
              className="min-w-0 flex-1 rounded-[10px] border border-[var(--kenar)] bg-[var(--zemin)] px-3 py-2 font-mono text-sm tracking-widest text-[var(--baslik)]"
            />
            <button
              type="submit"
              disabled={join.isPending || !code.trim()}
              className="rounded-[12px] bg-[var(--ana)] px-3 py-2 text-xs font-semibold text-[var(--ana-yazi)] disabled:opacity-45"
            >
              {t('Katıl')}
            </button>
          </form>
          {join.isError && (
            <p role="alert" className="text-xs text-[var(--baslik)]">
              {t((errorCode && ERROR_TEXT[errorCode]) || 'Katılamadın. Tekrar dene.')}
            </p>
          )}
        </>
      )}
    </section>
  );
}
