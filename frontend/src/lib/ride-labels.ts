import { t } from './i18n';

export function metersLabel(value?: number | null) {
  if (value === null || value === undefined) {
    return t('Olculmedi');
  }

  if (value >= 1000) {
    return `${(value / 1000).toFixed(1)} km`;
  }

  return `${Math.round(value)} m`;
}

export function minutesLabel(seconds?: number | null) {
  if (!seconds) {
    return t('Sure yok');
  }

  return t('{count} dk', { count: Math.max(1, Math.round(seconds / 60)) });
}

/** Türkçe araç rengi adını CSS rengine eşler (kabul kartındaki renk noktası için). */
export function cssColorFor(name?: string | null): string {
  const map: Record<string, string> = {
    beyaz: '#F4F4F4', siyah: '#1C1C1C', gri: '#9CA3AF', gumus: '#C7CCD1', 'gümüş': '#C7CCD1',
    kirmizi: '#DC2626', 'kırmızı': '#DC2626', mavi: '#2563EB', lacivert: '#1E3A8A',
    yesil: '#16A34A', 'yeşil': '#16A34A', sari: '#EAB308', 'sarı': '#EAB308',
    turuncu: '#EA580C', kahverengi: '#92400E', bordo: '#7F1D1D',
  };
  return map[(name ?? '').trim().toLowerCase()] ?? '#AFA79C';
}

export function qualityLabel(quality?: string | null) {
  switch (quality) {
    case 'EXCELLENT':
      return t('Cok uygun');
    case 'GOOD':
      return t('Uygun');
    case 'FAIR':
      return t('Yurunebilir');
    case 'FAR':
      return t('Uzak');
    case 'WRONG_DIRECTION':
      return t('Ters yon');
    default:
      return quality ?? t('Bekliyor');
  }
}

export function rejectionLabel(reason?: string | null) {
  switch (reason) {
    case 'NO_SEATS':
      return t('Uygun yer yok');
    case 'ROUTE_ORDER_MISMATCH':
      return t('Bu rota hedef yonune gitmiyor');
    case 'PICKUP_TOO_FAR':
      return t('Binis noktasi rotaya uzak');
    case 'DESTINATION_TOO_FAR':
      return t('Hedef rota bitisine uzak');
    case 'ROUTE_GEOMETRY_MISSING':
      return t('Rota geometrisi hazir degil');
    case 'NO_SAFE_STOP_POINT':
      return t('Yakında aracın güvenle durabileceği nokta yok');
    default:
      return reason ?? null;
  }
}

/** Biniş/iniş noktasının türü: ESHOT durağı adıyla, yoksa cadde/sokak. */
export function stopPointLabel(type?: string | null, name?: string | null) {
  switch (type) {
    case 'BUS_STOP':
      return name ? t('ESHOT durağı: {name}', { name }) : t('ESHOT durağı');
    case 'MAIN_STREET':
      return t('Ana cadde üzeri');
    case 'SIDE_STREET':
      return t('Ara sokak');
    default:
      return null;
  }
}

export function stopDistanceLabel(value?: number | null) {
  if (value !== null && value !== undefined && value <= 15) {
    return t('rota uzeri');
  }
  return metersLabel(value);
}
