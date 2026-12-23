import { type TFunction } from '../../lib/i18n';

// ── helpers ──────────────────────────────────────────────────────────────────

export function metersLabel(m?: number | null) {
  if (!m) return '';
  return m < 1000 ? `${Math.round(m)}m` : `${(m / 1000).toFixed(1)}km`;
}

export function minutesLabel(s?: number | null) {
  if (!s) return '—';
  const m = Math.round(s / 60);
  return m >= 60 ? `${Math.floor(m / 60)}s ${m % 60}dk` : `${m}dk`;
}

export function kmLabel(m?: number | null) {
  if (!m) return '—';
  return `${(m / 1000).toFixed(1)} km`;
}

export function qualityLabel(t: TFunction, q?: string | null) {
  const map: Record<string, string> = {
    EXCELLENT: t('Çok uygun'),
    GOOD: t('Uygun'),
    FAIR: t('Orta'),
    FAR: t('Uzak'),
  };
  return map[q ?? ''] ?? q ?? '';
}

export function initials(name: string) {
  return name.split(' ').map((p) => p[0]).join('').slice(0, 2).toUpperCase();
}

export function stopDistanceLabel(t: TFunction, m?: number | null) {
  if (!m || m < 50) return t('Rota üzeri');
  return metersLabel(m);
}
