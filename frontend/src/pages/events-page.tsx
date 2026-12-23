import { useMemo, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { useLocation, useNavigate } from 'react-router-dom';
import { fetchEvents } from '../lib/api';
import { useT } from '../lib/i18n';
import { pointsFromTl } from '../lib/points';
import { eventImage } from '../lib/event-image';
import { useAppStore } from '../store/app-store';
import { UI_ANIMATIONS_ENABLED } from '../lib/motion';
import type { TFunction } from '../lib/i18n';
import type { EventResponse } from '../types/api';

// Tür çipleri (Luma tarzı keşif). Yalnız veride bulunan türler gösterilir.
const TYPE_META: Record<string, { label: string; icon: string }> = {
  CONCERT: { label: 'Konser', icon: '🎵' },
  CAFE: { label: 'Kafe', icon: '☕' },
  SPORTS: { label: 'Spor', icon: '⚽' },
  NETWORKING: { label: 'Networking', icon: '🤝' },
  SEMINAR: { label: 'Seminer', icon: '🎓' },
  WORKSHOP: { label: 'Atölye', icon: '🛠' },
  OTHER: { label: 'Diğer', icon: '✨' },
};

function typeMeta(type?: string) {
  return (type && TYPE_META[type]) || TYPE_META.OTHER;
}

function dayBadge(date: Date) {
  return {
    day: date.toLocaleDateString('tr-TR', { day: '2-digit' }),
    month: date.toLocaleDateString('tr-TR', { month: 'short' }).replace('.', ''),
  };
}

function timeLabel(date: Date) {
  return date.toLocaleTimeString('tr-TR', { hour: '2-digit', minute: '2-digit' });
}

function dayName(date: Date) {
  return date.toLocaleDateString('tr-TR', { weekday: 'long' });
}

function tl(amount: number) {
  return `${Math.round(amount).toLocaleString('tr-TR')} TL`;
}

function isUserPaid(event: EventResponse) {
  return event.paymentMode === 'USER_PAID';
}

function fromPrice(event: EventResponse) {
  if (event.packages?.length) {
    return Math.min(...event.packages.map((pkg) => pkg.price));
  }
  return event.prepaidAmount;
}

// Fiyat etiketi: "90 TL / 50 Atla Puan'dan" (puan karşılığı sabit kurla hesaplanır).
function priceLabel(event: EventResponse, t: TFunction) {
  if (!isUserPaid(event)) return t('Şirket karşılar');
  const price = fromPrice(event);
  return `${tl(price)} / ${pointsFromTl(price)}'dan`;
}

function remainingOf(event: EventResponse) {
  return event.remainingCapacity ?? event.capacity - (event.reservedCount ?? 0);
}

// Gerçek kıtlık: kalan, kapasitenin %15'inin altındaysa "son ..." (uydurma değil).
function isLowStock(event: EventResponse) {
  const remaining = remainingOf(event);
  return remaining > 0 && event.capacity > 0 && remaining <= Math.max(1, Math.ceil(event.capacity * 0.15));
}

function ScarcityBadge({ event }: { event: EventResponse }) {
  const t = useT();
  const remaining = remainingOf(event);
  if (remaining <= 0) {
    return <span className="rounded-full bg-[var(--baslik)] px-2.5 py-1 text-[11px] font-semibold text-[var(--kart)]">{t('Dolu')}</span>;
  }
  if (isLowStock(event)) {
    return <span className="rounded-full bg-[var(--vurgu)] px-2.5 py-1 text-[11px] font-semibold text-[var(--vurgu-yazi)]">{t('Son {remaining} yer', { remaining })}</span>;
  }
  return <span className="rounded-full border border-[var(--kenar)] bg-[var(--kart)] px-2.5 py-1 text-[11px] font-medium text-[var(--baslik)]">{t('{remaining} yer', { remaining })}</span>;
}

export function EventsPage() {
  const t = useT();
  const navigate = useNavigate();
  const location = useLocation();
  const mode = useAppStore((state) => state.mode);
  const [search, setSearch] = useState('');
  const [typeFilter, setTypeFilter] = useState<string>('all');

  const banner = location.state?.message as string | undefined;

  const eventsQuery = useQuery({
    queryKey: ['events', mode],
    queryFn: () => fetchEvents(mode),
  });

  const events = useMemo(() => eventsQuery.data ?? [], [eventsQuery.data]);

  // Veride bulunan türler → çipler
  const availableTypes = useMemo(() => {
    const set = new Set<string>();
    events.forEach((event) => set.add(event.type ?? 'OTHER'));
    return Array.from(set);
  }, [events]);

  const filtered = useMemo(() => {
    const query = search.trim().toLocaleLowerCase('tr-TR');
    return events.filter((event) => {
      if (typeFilter !== 'all' && (event.type ?? 'OTHER') !== typeFilter) return false;
      if (!query) return true;
      return [event.title, event.venueName, event.companyName, event.description]
        .filter(Boolean)
        .some((value) => value!.toLocaleLowerCase('tr-TR').includes(query));
    });
  }, [events, typeFilter, search]);

  const featured = filtered[0] ?? null;
  const rest = featured ? filtered.filter((event) => event.id !== featured.id) : filtered;

  return (
    <div className="space-y-5">
      <section className="space-y-3">
        <div className="space-y-1">
          <h1 className="text-[24px] font-semibold text-[var(--baslik)]">{t('Etkinlikler')}</h1>
          <p className="text-sm text-[var(--altmetin)]">
            {mode === 'corporate' ? t('Şirket etkinlikleri ve ekip buluşmaları') : t('Konser, kafe ve buluşma akışları')}
          </p>
        </div>

        <input
          className="h-[46px] w-full rounded-[14px] border border-[var(--kenar)] bg-[var(--kart)] px-4 text-base text-[var(--baslik)] outline-none placeholder:text-[var(--altmetin)]"
          placeholder={t('Etkinlik, mekân veya ilçe ara…')}
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />

        {/* Tür çipleri */}
        <div className="no-scrollbar motion-scroll -mx-4 flex snap-x snap-proximity scroll-px-4 gap-2 overflow-x-auto px-4 pb-1">
          <button
            type="button"
            onClick={(e) => {
              setTypeFilter('all');
              centerChip(e.currentTarget);
            }}
            className={`flex h-10 shrink-0 snap-start items-center rounded-full border px-4 text-sm font-medium ${
              typeFilter === 'all' ? 'border-[var(--ana)] bg-[var(--ana)] text-[var(--ana-yazi)]' : 'border-[var(--kenar)] bg-[var(--kart)] text-[var(--baslik)]'
            }`}
          >
            {t('Tümü')}
          </button>
          {availableTypes.map((type) => {
            const meta = typeMeta(type);
            const active = typeFilter === type;
            return (
              <button
                key={type}
                type="button"
                onClick={(e) => {
                  setTypeFilter(type);
                  centerChip(e.currentTarget);
                }}
                className={`flex h-10 shrink-0 snap-start items-center gap-1.5 rounded-full border px-4 text-sm font-medium ${
                  active ? 'border-[var(--ana)] bg-[var(--ana)] text-[var(--ana-yazi)]' : 'border-[var(--kenar)] bg-[var(--kart)] text-[var(--baslik)]'
                }`}
              >
                <span>{meta.icon}</span>
                {t(meta.label)}
              </button>
            );
          })}
        </div>

        {banner ? (
          <div className="rounded-[14px] border border-[var(--ikincil)]/40 bg-[var(--kart)] px-4 py-3 text-sm text-[var(--baslik)]">
            {banner}
          </div>
        ) : null}
      </section>

      {eventsQuery.isLoading ? (
        <div className="rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)] px-4 py-8 text-center text-sm text-[var(--altmetin)]">
          {t('Etkinlikler yükleniyor…')}
        </div>
      ) : null}

      {eventsQuery.isError ? (
        <div className="rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)] px-4 py-8 text-center text-sm text-[var(--altmetin)]">
          {t('Etkinlikler yüklenemedi.')}
        </div>
      ) : null}

      {/* Öne çıkan */}
      {featured ? (
        <section
          className="overflow-hidden rounded-[18px] border border-[var(--kenar)] bg-[var(--kart)] active:scale-[0.99]"
          role="button"
          onClick={() => navigate(`/events/${featured.id}`)}
        >
          <div className="relative h-[168px]">
            <img src={eventImage(featured.id)} alt={featured.title} className="h-full w-full object-cover" />
            <div className="absolute inset-0 bg-gradient-to-t from-[rgba(28,26,23,0.8)] to-transparent" />
            <div className="absolute left-4 right-4 top-4 flex items-start justify-between">
              <span className="flex items-center gap-1.5 rounded-full bg-[rgba(28,26,23,0.55)] px-3 py-1 text-xs text-white">
                {typeMeta(featured.type).icon} {t(typeMeta(featured.type).label)}
              </span>
              <span className="rounded-full bg-[rgba(249,246,240,0.94)] px-3 py-1 text-xs font-semibold text-[var(--baslik)]">
                {priceLabel(featured, t)}
              </span>
            </div>
            <div className="absolute bottom-3 left-4 right-4">
              <h2 className="text-[21px] font-semibold leading-tight text-white">{featured.title}</h2>
            </div>
          </div>
          <div className="flex items-center justify-between gap-2 p-4">
            <div className="min-w-0 text-sm text-[var(--baslik)]">
              <p className="font-medium">
                {dayName(new Date(featured.eventDate))} · {timeLabel(new Date(featured.eventDate))}
              </p>
              <p className="truncate text-[var(--altmetin)]">{featured.venueName ?? featured.companyName ?? t('Platform')}</p>
            </div>
            <ScarcityBadge event={featured} />
          </div>
        </section>
      ) : null}

      {/* Liste */}
      <section className="space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-[18px] font-semibold text-[var(--baslik)]">{t('Yaklaşan etkinlikler')}</h2>
          <span className="text-xs text-[var(--altmetin)]">{t('{count} sonuç', { count: filtered.length })}</span>
        </div>

        {!eventsQuery.isLoading && filtered.length === 0 ? (
          <div className="rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)] px-4 py-8 text-center text-sm text-[var(--altmetin)]">
            {t('Bu seçim için uygun etkinlik yok.')}
          </div>
        ) : null}

        {rest.map((event) => {
          const date = new Date(event.eventDate);
          const badge = dayBadge(date);
          return (
            <article
              key={event.id}
              role="button"
              onClick={() => navigate(`/events/${event.id}`)}
              className="flex gap-3 rounded-[16px] border border-[var(--kenar)] bg-[var(--kart)] p-3 active:scale-[0.99]"
            >
              {/* Tarih-öncelikli rozet */}
              <div className="flex w-[56px] shrink-0 flex-col items-center justify-center rounded-[12px] bg-[var(--zemin)] py-2">
                <span className="text-[20px] font-bold leading-none text-[var(--baslik)]">{badge.day}</span>
                <span className="mt-0.5 text-[11px] uppercase text-[var(--altmetin)]">{badge.month}</span>
              </div>

              <div className="relative h-[72px] w-[72px] shrink-0 overflow-hidden rounded-[12px]">
                <img src={eventImage(event.id)} alt={event.title} className="h-full w-full object-cover" />
              </div>

              <div className="min-w-0 flex-1 space-y-1">
                <div className="flex items-center gap-1.5">
                  <span className="text-xs">{typeMeta(event.type).icon}</span>
                  <span className="text-[11px] text-[var(--altmetin)]">{t(typeMeta(event.type).label)}</span>
                  {event.chainLabel ? (
                    <span className="rounded-full bg-[var(--ana)]/12 px-2 py-0.5 text-[10px] font-semibold text-[var(--ana-metin)]">{t('Zincir')}</span>
                  ) : null}
                </div>
                <h3 className="truncate text-[15px] font-semibold text-[var(--baslik)]">{event.title}</h3>
                <p className="truncate text-xs text-[var(--altmetin)]">
                  {timeLabel(date)} · {event.venueName ?? event.companyName ?? t('Platform')}
                </p>
                <div className="flex items-center justify-between pt-0.5">
                  <span className="text-sm font-semibold text-[var(--baslik)]">{priceLabel(event, t)}</span>
                  <ScarcityBadge event={event} />
                </div>
              </div>
            </article>
          );
        })}
      </section>
    </div>
  );
}

/** Seçilen çipi şeridin ortasına kaydırır; animasyonlar kapalıysa anında getirir. */
function centerChip(chip: HTMLElement) {
  chip.scrollIntoView({
    behavior: UI_ANIMATIONS_ENABLED ? 'smooth' : 'auto',
    inline: 'center',
    block: 'nearest',
  });
}
