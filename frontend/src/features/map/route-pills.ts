import { BRAND } from '../../lib/brand';
import { t } from '../../lib/i18n';
import { type RouteCandidateResponse } from '../../types/api';
import { type GoogleMaps, googlePoint, type MapPoint } from './google';

/** Aday rotanın Google LatLng dizisi (önce encoded polyline, yoksa routePath). */
export function candidateGooglePath(g: GoogleMaps, candidate: RouteCandidateResponse): MapPoint[] {
  const decoded = candidate.routeEncodedPolyline && g.geometry?.encoding
    ? g.geometry.encoding.decodePath(candidate.routeEncodedPolyline)
    : [];
  return decoded.length > 1 ? decoded : (candidate.routePath ?? []).map(googlePoint);
}

/**
 * Etiketin konacağı nokta: `path` üzerinde `reference` rotasından EN UZAK nokta.
 * Alternatif rotaların çoğu önerilen rotayla üst üste biner; etiketi ayrıştıkları yere
 * koyarsak hangi çizgiye ait olduğu net olur (Google Maps de böyle yapar).
 */
export function labelAnchor(path: MapPoint[], reference: MapPoint[]): MapPoint | null {
  if (path.length === 0) return null;
  if (reference.length === 0) return path[Math.floor(path.length / 2)];
  const lat = (p: MapPoint) => (typeof p.lat === 'function' ? p.lat() : p.lat);
  const lng = (p: MapPoint) => (typeof p.lng === 'function' ? p.lng() : p.lng);
  const pathStep = Math.max(1, Math.floor(path.length / 150));
  const refStep = Math.max(1, Math.floor(reference.length / 300));
  let best = path[Math.floor(path.length / 2)];
  let bestDistance = -1;
  for (let i = 0; i < path.length; i += pathStep) {
    const cosLat = Math.cos((lat(path[i]) * Math.PI) / 180);
    let nearest = Infinity;
    for (let j = 0; j < reference.length; j += refStep) {
      const dx = (lng(path[i]) - lng(reference[j])) * cosLat;
      const dy = lat(path[i]) - lat(reference[j]);
      nearest = Math.min(nearest, dx * dx + dy * dy);
    }
    if (nearest > bestDistance) {
      bestDistance = nearest;
      best = path[i];
    }
  }
  return best;
}

/** Balon metni: "4 durak · 32 dk" */
export function routePillText(candidate: RouteCandidateResponse) {
  const minutes = Math.max(1, Math.round((candidate.durationSeconds ?? 0) / 60));
  return t('{stops} durak · {minutes} dk', { stops: candidate.coveredStopCount, minutes });
}

/** Rota üstündeki balon (SVG). Seçili rota dolu renkli, diğerleri beyaz. */
export function routePillIcon(g: GoogleMaps, text: string, selected: boolean) {
  const width = Math.round(18 + text.length * 7.2);
  const height = 26;
  const fill = selected ? BRAND.ana : '#FFFFFF';
  const color = selected ? '#FFFFFF' : BRAND.murekkep;
  const stroke = selected ? '#FFFFFF' : BRAND.pasif;
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}">`
    + `<rect x="1" y="1" width="${width - 2}" height="${height - 2}" rx="12" fill="${fill}" stroke="${stroke}" stroke-width="1.5"/>`
    + `<text x="50%" y="17.5" text-anchor="middle" font-family="Onest,Segoe UI,Arial,sans-serif" font-size="12" font-weight="700" fill="${color}">${text}</text>`
    + '</svg>';
  return {
    url: `data:image/svg+xml;charset=UTF-8,${encodeURIComponent(svg)}`,
    scaledSize: new g.Size(width, height),
    anchor: new g.Point(width / 2, height / 2),
  };
}
