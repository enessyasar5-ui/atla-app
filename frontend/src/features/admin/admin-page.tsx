import { useState, type ReactNode } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Navigate, useOutletContext } from 'react-router-dom';
import { api, apiError } from '../../lib/api';
import { useT } from '../../lib/i18n';
import type { ProfileResponse } from '../../types/api';

/**
 * Yönetici ekranı (/yonetim): bekleyen kararlar tek yerde (docs/features/README.md → admin-page).
 * Güvenlik burada değil sunucudadır: bütün /api/admin uçları ROLE_ADMIN ister; bu sayfa yalnızca gösterir.
 */
type Company = { id: number; name: string };
type Invite = { id: number; code: string; maxUses: number; usedCount: number; expiresAt: string; usable: boolean };
type Member = { userId: number; fullName: string };
type DriverApplication = {
  id: number; fullName: string; licenseNumber?: string; plateNumber?: string; brandModel?: string; color?: string;
  seatCount?: number; insurancePolicyNumber?: string; reviewReason?: string | null;
};
type Decision = { id: number; adminName: string; action: string; targetId?: number | null; outcome?: string | null; createdAt: string };
type Place = { id: number; latitude: number; longitude: number; note?: string | null };
type Objection = Place & { reason?: string | null };
type Hazard = Place & { nearbyReporters: number };
type Report = { id: number; reporterName: string; reportedName: string; category: string; description?: string | null; status: string };

const BUTTON = 'rounded-[12px] px-3 py-2 text-xs font-semibold disabled:opacity-45';
const MAIN = `${BUTTON} bg-[var(--ana)] text-[var(--ana-yazi)]`;
const PLAIN = `${BUTTON} border border-[var(--kenar)] text-[var(--baslik)]`;
const INPUT = 'min-w-0 rounded-[10px] border border-[var(--kenar)] bg-[var(--zemin)] px-3 py-2 text-xs text-[var(--baslik)]';

const REASON: Record<string, string> = {
  NO_STOP: 'Otoyol, rampa, köprü, tünel ya da kavşak',
  FAST_ROAD: 'Hızlı yol',
};

/** Listeyi yükler; karar verilince yeniden yükler. */
function useList<T>(path: string) {
  return useQuery({ queryKey: ['admin', path], queryFn: async () => (await api.get<T[]>(path)).data });
}

function useAction() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: async (request: { method: 'post' | 'patch' | 'delete'; url: string; data?: unknown }) => (await api.request(request)).data,
    onSettled: () => client.invalidateQueries({ queryKey: ['admin'] }),
  });
}

function ActionError({ error }: { error: unknown }) {
  const t = useT();
  if (!error) return null;
  return <p role="alert" className="text-xs text-[var(--baslik)]">{apiError(error).message ?? t('İşlem olmadı. Tekrar dene.')}</p>;
}

function Section({ title, query, empty, children }: {
  title: string;
  query: { isLoading: boolean; isError: boolean; data?: unknown[] };
  empty: string;
  children: ReactNode;
}) {
  const t = useT();
  return (
    <section aria-label={title} className="space-y-3 rounded-[18px] border border-[var(--kenar)] bg-[var(--kart)] p-4">
      <h2 className="text-sm font-semibold text-[var(--baslik)]">
        {title}{query.data && query.data.length > 0 ? ` (${query.data.length})` : ''}
      </h2>
      {query.isLoading && <p className="text-xs text-[var(--altmetin)]">{t('Yükleniyor…')}</p>}
      {query.isError && <p role="alert" className="text-xs text-[var(--baslik)]">{t('Liste alınamadı. Sayfayı yenile.')}</p>}
      {query.data?.length === 0 && <p className="text-xs text-[var(--altmetin)]">{empty}</p>}
      {children}
    </section>
  );
}

function Item({ children }: { children: ReactNode }) {
  return <li className="space-y-2 rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] p-3 text-xs text-[var(--baslik)]">{children}</li>;
}

function MapLink({ place }: { place: Place }) {
  const t = useT();
  return (
    <a
      href={`https://www.google.com/maps/search/?api=1&query=${place.latitude},${place.longitude}`}
      target="_blank"
      rel="noreferrer noopener"
      className="font-semibold underline"
    >
      {t('Haritada bak')}
    </a>
  );
}

function CompanyInvites({ company }: { company: Company }) {
  const t = useT();
  const invites = useList<Invite>(`/api/admin/companies/${company.id}/invites`);
  const members = useList<Member>(`/api/admin/companies/${company.id}/members`);
  const action = useAction();
  const [maxUses, setMaxUses] = useState('20');
  const [validDays, setValidDays] = useState('14');
  const [leaving, setLeaving] = useState<number | null>(null);

  return (
    <Item>
      <p className="font-semibold">{company.name}</p>
      <form
        className="flex flex-wrap items-end gap-2"
        onSubmit={(event) => {
          event.preventDefault();
          action.mutate({ method: 'post', url: `/api/admin/companies/${company.id}/invites`, data: { maxUses: Number(maxUses), validDays: Number(validDays) } });
        }}
      >
        <label className="space-y-1">
          <span className="block text-[var(--altmetin)]">{t('Kaç kişi')}</span>
          <input type="number" min={1} max={500} required value={maxUses} onChange={(event) => setMaxUses(event.target.value)} className={`${INPUT} w-20`} />
        </label>
        <label className="space-y-1">
          <span className="block text-[var(--altmetin)]">{t('Kaç gün')}</span>
          <input type="number" min={1} max={90} required value={validDays} onChange={(event) => setValidDays(event.target.value)} className={`${INPUT} w-20`} />
        </label>
        <button type="submit" disabled={action.isPending} className={MAIN}>{t('Kod üret')}</button>
      </form>
      <ActionError error={action.error} />
      <ul className="space-y-1">
        {invites.data?.map((invite) => (
          <li key={invite.id} className="flex items-center justify-between gap-2">
            <span>
              <code className="font-mono font-bold tracking-widest">{invite.code}</code>{' '}
              <span className="text-[var(--altmetin)]">
                {invite.usable
                  ? t('{used}/{max} kişi · son gün {date}', { used: invite.usedCount, max: invite.maxUses, date: new Date(invite.expiresAt).toLocaleDateString('tr-TR') })
                  : t('kapalı')}
              </span>
            </span>
            {invite.usable && (
              <button type="button" disabled={action.isPending} className={PLAIN} onClick={() => action.mutate({ method: 'delete', url: `/api/admin/company-invites/${invite.id}` })}>
                {t('Kapat')}
              </button>
            )}
          </li>
        ))}
      </ul>
      {members.data && members.data.length > 0 && (
        <details>
          <summary className="cursor-pointer text-[var(--altmetin)]">{t('{n} üye', { n: members.data.length })}</summary>
          <ul className="mt-2 space-y-1">
            {members.data.map((member) => (
              <li key={member.userId} className="flex items-center justify-between gap-2">
                <span>{member.fullName}</span>
                <button
                  type="button"
                  disabled={action.isPending}
                  className={PLAIN}
                  onClick={() => {
                    if (leaving !== member.userId) {
                      setLeaving(member.userId);
                      return;
                    }
                    setLeaving(null);
                    action.mutate({ method: 'delete', url: `/api/admin/companies/${company.id}/members/${member.userId}` });
                  }}
                >
                  {leaving === member.userId ? t('Emin misin? Çıkar') : t('Çıkar')}
                </button>
              </li>
            ))}
          </ul>
        </details>
      )}
    </Item>
  );
}

function Companies() {
  const t = useT();
  const companies = useList<Company>('/api/admin/companies');
  const action = useAction();
  const [name, setName] = useState('');
  return (
    <Section title={t('Şirketler ve davet kodları')} query={companies} empty={t('Henüz şirket yok.')}>
      <form
        className="flex gap-2"
        onSubmit={(event) => {
          event.preventDefault();
          action.mutate({ method: 'post', url: '/api/admin/companies', data: { name } }, { onSuccess: () => setName('') });
        }}
      >
        <input value={name} onChange={(event) => setName(event.target.value)} aria-label={t('Yeni şirketin adı')} placeholder={t('Yeni şirketin adı')} required maxLength={120} className={`${INPUT} flex-1`} />
        <button type="submit" disabled={action.isPending} className={MAIN}>{t('Ekle')}</button>
      </form>
      <ActionError error={action.error} />
      <ul className="space-y-2">{companies.data?.map((company) => <CompanyInvites key={company.id} company={company} />)}</ul>
    </Section>
  );
}

function DriverApplications() {
  const t = useT();
  const applications = useList<DriverApplication>('/api/admin/driver-applications');
  const action = useAction();
  const decide = (id: number, status: string) => action.mutate({ method: 'patch', url: `/api/drivers/applications/${id}/status?status=${status}` });
  return (
    <Section title={t('Sürücü başvuruları')} query={applications} empty={t('Bekleyen başvuru yok.')}>
      <ul className="space-y-2">
        {applications.data?.map((application) => (
          <Item key={application.id}>
            <p className="font-semibold">{application.fullName}</p>
            <p>{[application.plateNumber, application.brandModel, application.color, application.seatCount ? t('{n} koltuk', { n: application.seatCount }) : null].filter(Boolean).join(' · ')}</p>
            <p className="text-[var(--altmetin)]">{t('Ehliyet: {no}', { no: application.licenseNumber ?? '-' })} · {t('Sigorta: {no}', { no: application.insurancePolicyNumber ?? '-' })}</p>
            {application.reviewReason && <p role="note" className="font-semibold">{t('Dikkat:')} {application.reviewReason}</p>}
            <div className="flex gap-2">
              <button type="button" disabled={action.isPending} className={MAIN} onClick={() => decide(application.id, 'APPROVED')}>{t('Onayla')}</button>
              <button type="button" disabled={action.isPending} className={PLAIN} onClick={() => decide(application.id, 'REJECTED')}>{t('Reddet')}</button>
            </div>
          </Item>
        ))}
      </ul>
      <ActionError error={action.error} />
    </Section>
  );
}

function Objections() {
  const t = useT();
  const objections = useList<Objection>('/api/admin/stop-objections');
  const action = useAction();
  const decide = (id: number, status: string) => action.mutate({ method: 'patch', url: `/api/admin/stop-objections/${id}`, data: { status } });
  return (
    <Section title={t('"Burası yasak değil" itirazları')} query={objections} empty={t('Bekleyen itiraz yok.')}>
      <p className="text-xs text-[var(--altmetin)]">{t('Onaylarsan 30 m çevresi, kendi durağını seçen yolculara açılır. Emin değilsen onaylama.')}</p>
      <ul className="space-y-2">
        {objections.data?.map((objection) => (
          <Item key={objection.id}>
            <p>{t(REASON[objection.reason ?? ''] ?? 'Neden yazılmamış')} · <MapLink place={objection} /></p>
            {objection.note && <p>{objection.note}</p>}
            <div className="flex gap-2">
              <button type="button" disabled={action.isPending} className={MAIN} onClick={() => decide(objection.id, 'APPROVED')}>{t('Haklı, yeri aç')}</button>
              <button type="button" disabled={action.isPending} className={PLAIN} onClick={() => decide(objection.id, 'REJECTED')}>{t('Yasak kalsın')}</button>
            </div>
          </Item>
        ))}
      </ul>
      <ActionError error={action.error} />
    </Section>
  );
}

function Hazards() {
  const t = useT();
  const hazards = useList<Hazard>('/api/admin/stop-hazards');
  const action = useAction();
  const decide = (id: number, status: string) => action.mutate({ method: 'patch', url: `/api/admin/stop-hazards/${id}`, data: { status } });
  return (
    <Section title={t('Sürücülerden "burada durulmaz"')} query={hazards} empty={t('Bekleyen bildirim yok.')}>
      <ul className="space-y-2">
        {hazards.data?.map((hazard) => (
          <Item key={hazard.id}>
            <p>{t('{n} sürücü bildirdi', { n: hazard.nearbyReporters })} · <MapLink place={hazard} /></p>
            {hazard.note && <p>{hazard.note}</p>}
            <div className="flex gap-2">
              <button type="button" disabled={action.isPending} className={MAIN} onClick={() => decide(hazard.id, 'CONFIRMED')}>{t('Doğru, yeri kapat')}</button>
              <button type="button" disabled={action.isPending} className={PLAIN} onClick={() => decide(hazard.id, 'REJECTED')}>{t('Yanlış bildirim')}</button>
            </div>
          </Item>
        ))}
      </ul>
      <ActionError error={action.error} />
    </Section>
  );
}

function Reports() {
  const t = useT();
  const reports = useList<Report>('/api/admin/reports');
  const action = useAction();
  const [notes, setNotes] = useState<Record<number, string>>({});
  return (
    <Section title={t('Şikâyetler')} query={reports} empty={t('Açık şikâyet yok.')}>
      <ul className="space-y-2">
        {reports.data?.map((report) => (
          <Item key={report.id}>
            <p className="font-semibold">{t('{who}, {whom} hakkında', { who: report.reporterName, whom: report.reportedName })} · {report.category}</p>
            {report.description && <p>{report.description}</p>}
            <input
              value={notes[report.id] ?? ''}
              onChange={(event) => setNotes({ ...notes, [report.id]: event.target.value })}
              aria-label={t('Ne yapıldı?')}
              placeholder={t('Ne yapıldı?')}
              className={`${INPUT} w-full`}
            />
            <button
              type="button"
              disabled={action.isPending || !notes[report.id]?.trim()}
              className={MAIN}
              onClick={() => action.mutate({ method: 'patch', url: `/api/admin/reports/${report.id}`, data: { status: 'CLOSED', adminNote: notes[report.id] } })}
            >
              {t('Notla kapat')}
            </button>
          </Item>
        ))}
      </ul>
      <ActionError error={action.error} />
    </Section>
  );
}

const ACTION: Record<string, string> = {
  DRIVER_STATUS: 'Sürücü', REPORT: 'Şikâyet', STOP_OBJECTION: 'Durak itirazı', STOP_HAZARD: '"Durulmaz" bildirimi',
  COMPANY_CREATED: 'Şirket açıldı', INVITE_CREATED: 'Kod üretildi', INVITE_REVOKED: 'Kod kapatıldı', MEMBER_REMOVED: 'Üye çıkarıldı',
};

function DecisionLog() {
  const t = useT();
  const decisions = useList<Decision>('/api/admin/decisions');
  return (
    <Section title={t('Son kararlar')} query={decisions} empty={t('Henüz karar yok.')}>
      <ul className="space-y-1 text-xs text-[var(--baslik)]">
        {decisions.data?.slice(0, 20).map((decision) => (
          <li key={decision.id}>
            <span className="text-[var(--altmetin)]">{new Date(decision.createdAt).toLocaleString('tr-TR', { dateStyle: 'short', timeStyle: 'short' })}</span>{' '}
            {decision.adminName} · {t(ACTION[decision.action] ?? decision.action)}{decision.targetId ? ` #${decision.targetId}` : ''}{decision.outcome ? ` · ${decision.outcome}` : ''}
          </li>
        ))}
      </ul>
    </Section>
  );
}

export default function AdminPage() {
  const t = useT();
  const { profile } = useOutletContext<{ profile: ProfileResponse }>();
  if (profile.role !== 'ADMIN') return <Navigate to="/profile" replace />;
  return (
    <div className="space-y-4">
      <h1 className="text-[24px] font-semibold text-[var(--baslik)]">{t('Yönetim')}</h1>
      <DriverApplications />
      <Reports />
      <Objections />
      <Hazards />
      <Companies />
      <DecisionLog />
    </div>
  );
}
