import { useEffect, useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useParams } from 'react-router-dom';
import { api } from '../../lib/api';
import { useT } from '../../lib/i18n';
import { useFeature } from '../../lib/features';
import { Logo } from '../../components/logo';

/**
 * Yolculuk güvenliği (özellik: trip-safety, docs/features/README.md):
 * - <SafetyActions/>  : "Yolculuğu paylaş" + basılı tutulan acil durum butonu
 * - <TripWatchPage/>  : /izle/:token — yakının açtığı, girişsiz izleme sayfası
 * - <EmergencyContactForm/> : profilde acil durum kişisi
 */

type PublicTrip = {
  driverFirstName?: string | null;
  vehicle?: string | null;
  plate?: string | null;
  color?: string | null;
  status: string;
  latitude?: number | null;
  longitude?: number | null;
  locationAt?: string | null;
  pickupName?: string | null;
  dropoffName?: string | null;
  emergency: boolean;
  expiresAt: string;
};

const HOLD_MS = 3000;

export function SafetyActions({ rideRequestId }: { rideRequestId?: number }) {
  const t = useT();
  const enabled = useFeature('trip-safety');
  const [message, setMessage] = useState<string | null>(null);
  const [holding, setHolding] = useState(false);
  const timer = useRef<number | null>(null);

  const share = useMutation({
    mutationFn: async () => (await api.post<{ url: string }>('/api/safety/share-links', { rideRequestId })).data,
    onSuccess: async ({ url }) => {
      const text = t('Atla! yolculuğumu canlı izleyebilirsin: {url}', { url });
      try {
        if (navigator.share) {
          await navigator.share({ title: 'Atla!', text, url });
          return;
        }
        await navigator.clipboard.writeText(url);
        setMessage(t('İzleme linki kopyalandı. Yakınına gönder.'));
      } catch {
        setMessage(url);
      }
    },
    onError: () => setMessage(t('Link oluşturulamadı')),
  });

  const emergency = useMutation({
    mutationFn: async (coords: { latitude?: number; longitude?: number }) =>
      (await api.post<{ smsSent: boolean; contactName?: string | null }>('/api/safety/emergency', { rideRequestId, ...coords })).data,
    onSuccess: (result) => {
      setMessage(result.smsSent
        ? t('{name} kişisine konumun gönderildi.', { name: result.contactName ?? '' })
        : result.contactName
          ? t('{name} kişisine SMS gönderilemedi. Onu kendin ara.', { name: result.contactName })
          : t('Acil durum kaydedildi. Acil durum kişisi eklemek için Profil\'e git.'));
    },
  });

  function triggerEmergency() {
    // Önce arama: ağ ya da konum beklenmez
    window.location.href = 'tel:112';
    const send = (coords: { latitude?: number; longitude?: number }) => emergency.mutate(coords);
    if (navigator.geolocation) {
      navigator.geolocation.getCurrentPosition(
        (position) => send({ latitude: position.coords.latitude, longitude: position.coords.longitude }),
        () => send({}),
        { timeout: 4000 },
      );
    } else {
      send({});
    }
  }

  function startHold() {
    setHolding(true);
    timer.current = window.setTimeout(() => {
      setHolding(false);
      triggerEmergency();
    }, HOLD_MS);
  }

  function cancelHold() {
    setHolding(false);
    if (timer.current) window.clearTimeout(timer.current);
  }

  if (!enabled) return null;

  return (
    <div className="mt-2.5 space-y-2">
      <div className="grid grid-cols-2 gap-2">
        {rideRequestId != null && (
          <button
            type="button"
            disabled={share.isPending}
            onClick={() => share.mutate()}
            className="rounded-[14px] border border-[var(--kenar)] bg-[var(--kart)] py-2.5 text-xs font-semibold text-[var(--baslik)] disabled:opacity-45"
          >
            {t('Yolculuğu paylaş')}
          </button>
        )}
        <button
          type="button"
          onPointerDown={startHold}
          onPointerUp={cancelHold}
          onPointerLeave={cancelHold}
          onContextMenu={(event) => event.preventDefault()}
          aria-label={t('Acil durum: 3 saniye basılı tut, 112 aranır')}
          className={`relative overflow-hidden rounded-[14px] border-2 border-[var(--baslik)] py-2.5 text-xs font-bold text-[var(--baslik)] ${rideRequestId == null ? 'col-span-2' : ''}`}
        >
          <span
            aria-hidden
            className="absolute inset-y-0 left-0 bg-[var(--baslik)]/15"
            style={{ width: holding ? '100%' : '0%', transition: holding ? `width ${HOLD_MS}ms linear` : 'none' }}
          />
          <span className="relative">{holding ? t('Bırakma… 112 aranacak') : t('ACİL · basılı tut')}</span>
        </button>
      </div>
      {message && <p className="break-all text-[11px] text-[var(--altmetin)]">{message}</p>}
    </div>
  );
}

export function TripWatchPage() {
  const t = useT();
  const { token } = useParams();
  const query = useQuery({
    queryKey: ['trip-watch', token],
    queryFn: async () => (await api.get<PublicTrip>(`/api/public/trip-share/${token}`)).data,
    refetchInterval: 5000,
    retry: false,
  });
  const [, force] = useState(0);
  useEffect(() => {
    const id = window.setInterval(() => force((n) => n + 1), 15000);
    return () => window.clearInterval(id);
  }, []);

  const trip = query.data;
  const statusText: Record<string, string> = {
    PENDING: t('Sürücü onayı bekleniyor'),
    APPROVED: t('Sürücü yolda, biniş bekleniyor'),
    ON_BOARD: t('Araçta, yolculuk sürüyor'),
  };

  return (
    <main className="mx-auto min-h-screen max-w-[480px] space-y-4 px-4 py-6">
      <Logo className="h-9 w-auto" />
      {query.isError && (
        <p className="rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)] p-4 text-sm text-[var(--baslik)]">
          {t('Bu izleme linki süresi dolmuş ya da yolculuk tamamlanmış.')}
        </p>
      )}
      {trip && (
        <>
          {trip.emergency && (
            <p className="rounded-[16px] border-2 border-[var(--baslik)] p-3 text-sm font-bold text-[var(--baslik)]">
              {t('ACİL DURUM bildirildi. Ulaşamıyorsan 112\'yi ara.')}
            </p>
          )}
          <section className="space-y-1 rounded-[18px] border border-[var(--kenar)] bg-[var(--kart)] p-4">
            <p className="text-xs text-[var(--altmetin)]">{statusText[trip.status] ?? trip.status}</p>
            <p className="font-baslik text-lg font-bold text-[var(--baslik)]">{trip.driverFirstName ?? t('Sürücü')}</p>
            <p className="text-sm text-[var(--baslik)]">
              {[trip.vehicle, trip.color].filter(Boolean).join(' · ')}
            </p>
            {trip.plate && (
              <p className="inline-block rounded-[8px] border-2 border-[var(--baslik)] px-2 py-0.5 font-mono text-base font-bold tracking-wider text-[var(--baslik)]">
                {trip.plate}
              </p>
            )}
            <p className="pt-2 text-xs text-[var(--altmetin)]">
              {trip.pickupName ?? '—'} → {trip.dropoffName ?? '—'}
            </p>
          </section>
          <section className="rounded-[18px] border border-[var(--kenar)] bg-[var(--kart)] p-4">
            {trip.latitude != null && trip.longitude != null ? (
              <>
                <p className="text-sm font-semibold text-[var(--baslik)]">{t('Son konum')}</p>
                <p className="text-xs text-[var(--altmetin)]">
                  {trip.locationAt ? new Date(trip.locationAt).toLocaleTimeString('tr-TR') : ''}
                </p>
                <a
                  href={`https://www.google.com/maps?q=${trip.latitude},${trip.longitude}`}
                  target="_blank"
                  rel="noreferrer"
                  className="mt-3 inline-block rounded-[12px] bg-[var(--ana)] px-4 py-2 text-sm font-semibold text-[var(--ana-yazi)]"
                >
                  {t('Haritada aç')}
                </a>
              </>
            ) : (
              <p className="text-sm text-[var(--altmetin)]">{t('Canlı konum henüz yok (sürüş başlayınca görünür).')}</p>
            )}
          </section>
          <p className="text-[11px] text-[var(--altmetin)]">
            {t('Bu link {time} saatine kadar geçerli. Sayfa kendini yeniler.', {
              time: new Date(trip.expiresAt).toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit' }),
            })}
          </p>
        </>
      )}
    </main>
  );
}

export function EmergencyContactForm() {
  const t = useT();
  const enabled = useFeature('trip-safety');
  const queryClient = useQueryClient();
  const query = useQuery({
    queryKey: ['emergency-contact'],
    queryFn: async () => (await api.get<{ name?: string | null; phone?: string | null }>('/api/safety/emergency-contact')).data,
    enabled,
  });
  const [name, setName] = useState<string | null>(null);
  const [phone, setPhone] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const mutation = useMutation({
    mutationFn: async () => (await api.put('/api/safety/emergency-contact', {
      name: name ?? query.data?.name ?? '',
      phone: phone ?? query.data?.phone ?? '',
    })).data,
    onSuccess: async () => {
      setSaved(true);
      await queryClient.invalidateQueries({ queryKey: ['emergency-contact'] });
    },
  });
  if (!enabled) return null;
  const inputClass = 'h-10 w-full rounded-[12px] border border-[var(--kenar)] bg-[var(--zemin)] px-3 text-sm text-[var(--baslik)] outline-none';
  return (
    <div className="space-y-2 rounded-[18px] border border-[var(--kenar)] bg-[var(--kart)] p-4">
      <p className="text-sm font-semibold text-[var(--baslik)]">{t('Acil durum kişisi')}</p>
      <p className="text-xs text-[var(--altmetin)]">{t('Acil buton 112 aramasını açar. Bu kişiye otomatik SMS henüz gitmiyor.')}</p>
      <input className={inputClass} placeholder={t('Ad')} value={name ?? query.data?.name ?? ''} onChange={(e) => { setName(e.target.value); setSaved(false); }} />
      <input className={inputClass} placeholder={t('Telefon (05xx...)')} inputMode="tel" value={phone ?? query.data?.phone ?? ''} onChange={(e) => { setPhone(e.target.value); setSaved(false); }} />
      <button type="button" disabled={mutation.isPending} onClick={() => mutation.mutate()} className="rounded-[12px] bg-[var(--ana)] px-4 py-2 text-xs font-semibold text-[var(--ana-yazi)] disabled:opacity-45">
        {saved ? t('Kaydedildi ✓') : t('Kaydet')}
      </button>
      {mutation.isError && <p className="text-xs text-[var(--baslik)]">{t('Telefon numarası geçersiz')}</p>}
    </div>
  );
}
