import { type RouteGeometryPoint } from '../types/api';

export type LatLng = {
  latitude: number;
  longitude: number;
};

/** Google encoded polyline → koordinatlar (yaya rotasını haritada çizmek için). */
export function decodePolyline(encoded: string): LatLng[] {
  const points: LatLng[] = [];
  let index = 0;
  let lat = 0;
  let lng = 0;
  while (index < encoded.length) {
    for (const axis of [0, 1]) {
      let result = 0;
      let shift = 0;
      let byte: number;
      do {
        byte = encoded.charCodeAt(index++) - 63;
        result |= (byte & 0x1f) << shift;
        shift += 5;
      } while (byte >= 0x20 && index < encoded.length);
      const delta = result & 1 ? ~(result >> 1) : result >> 1;
      if (axis === 0) lat += delta; else lng += delta;
    }
    points.push({ latitude: lat / 1e5, longitude: lng / 1e5 });
  }
  return points;
}

export function coordinateText(point?: LatLng | null) {
  if (point == null || typeof point.latitude !== 'number' || typeof point.longitude !== 'number') {
    return '—';
  }
  return `${point.latitude.toFixed(5)}, ${point.longitude.toFixed(5)}`;
}

export function isSamePoint(left: LatLng, right: LatLng) {
  return left.latitude === right.latitude && left.longitude === right.longitude;
}

/** Aynı yer sayılır: ~30 metreden yakın. */
export function isSameCoordinate(left: LatLng, right: LatLng) {
  return Math.abs(left.latitude - right.latitude) < 0.0003
    && Math.abs(left.longitude - right.longitude) < 0.0003;
}

export function clamp(value: number, min: number, max: number) {
  return Math.max(min, Math.min(max, value));
}

/** Yol dizisinde verilen noktaya en yakın indeks (basit karesel mesafe). */
function nearestIndexOnPath(path: Array<{ latitude: number; longitude: number }>, target: { latitude: number; longitude: number }): number {
  let best = 0;
  let bestDist = Infinity;
  for (let i = 0; i < path.length; i++) {
    const dLat = path[i].latitude - target.latitude;
    const dLng = path[i].longitude - target.longitude;
    const dist = dLat * dLat + dLng * dLng;
    if (dist < bestDist) { bestDist = dist; best = i; }
  }
  return best;
}

/**
 * Sürücünün tam rotasını yolcunun YALNIZ kendi ayağına kırp: biniş→iniş dilimi.
 * Sürücü konum gizliliği — yolcu, biniş durağından öncesini (sürücünün nereden geldiğini) görmez.
 */
export function cropRouteBetween<T extends { latitude: number; longitude: number }>(
  path: T[],
  from: { latitude: number; longitude: number },
  to: { latitude: number; longitude: number },
): Array<{ latitude: number; longitude: number }> {
  if (path.length < 2) return [from, to];
  let i = nearestIndexOnPath(path, from);
  let j = nearestIndexOnPath(path, to);
  if (i > j) { const t = i; i = j; j = t; } // rota yönünü koru
  const slice = path.slice(i, j + 1);
  // Uçları tam biniş/iniş noktalarına sabitle (temiz başlangıç/bitiş)
  return [from, ...slice, to];
}

export function distanceBetweenMeters(left: LatLng, right: LatLng) {
  const latitudeMeters = (left.latitude - right.latitude) * 111_320;
  const averageLatitude = ((left.latitude + right.latitude) / 2) * (Math.PI / 180);
  const longitudeMeters = (left.longitude - right.longitude) * 111_320 * Math.cos(averageLatitude);
  return Math.sqrt(latitudeMeters ** 2 + longitudeMeters ** 2);
}

function pointToSegmentDistanceMeters(point: LatLng, start: LatLng, end: LatLng) {
  const averageLatitude = ((point.latitude + start.latitude + end.latitude) / 3) * (Math.PI / 180);
  const toXY = (candidate: LatLng) => ({
    x: candidate.longitude * 111_320 * Math.cos(averageLatitude),
    y: candidate.latitude * 111_320,
  });
  const p = toXY(point);
  const a = toXY(start);
  const b = toXY(end);
  const dx = b.x - a.x;
  const dy = b.y - a.y;
  const lengthSquared = dx * dx + dy * dy;

  if (lengthSquared === 0) {
    return distanceBetweenMeters(point, start);
  }

  const t = clamp(((p.x - a.x) * dx + (p.y - a.y) * dy) / lengthSquared, 0, 1);
  const projected = {
    x: a.x + t * dx,
    y: a.y + t * dy,
  };

  return Math.sqrt((p.x - projected.x) ** 2 + (p.y - projected.y) ** 2);
}

function distanceToRoutePathMeters(point: LatLng, path: LatLng[]) {
  if (path.length < 2) {
    return Number.POSITIVE_INFINITY;
  }

  return path.slice(0, -1).reduce((minimumDistance, start, index) => Math.min(
    minimumDistance,
    pointToSegmentDistanceMeters(point, start, path[index + 1]),
  ), Number.POSITIVE_INFINITY);
}

export function pathWithRequiredWaypoints(path: RouteGeometryPoint[] | undefined, origin: LatLng, waypoints: LatLng[], destination: LatLng) {
  const basePath = path && path.length >= 2 ? path : [origin, destination];
  if (waypoints.length === 0) {
    return basePath;
  }

  const missesWaypoint = waypoints.some((waypoint) => distanceToRoutePathMeters(waypoint, basePath) > 250);
  return missesWaypoint ? [origin, ...waypoints, destination] : basePath;
}

export function offsetDisplayPoint(point: LatLng, index: number, count: number) {
  if (count <= 1) {
    return point;
  }

  const angle = (index / count) * Math.PI * 2;
  const radiusMeters = 22 + count * 4;
  const latitudeOffset = (Math.sin(angle) * radiusMeters) / 111_320;
  const longitudeOffset = (Math.cos(angle) * radiusMeters)
    / (111_320 * Math.cos(point.latitude * (Math.PI / 180)));

  return {
    latitude: point.latitude + latitudeOffset,
    longitude: point.longitude + longitudeOffset,
  };
}

export function dedupeRouteWaypoints(points: Array<LatLng & { offset: number }>, destination: LatLng) {
  const seenWaypoints = new Set<string>();
  return points
    .sort((left, right) => left.offset - right.offset)
    .filter((point) => !isSameCoordinate(point, destination))
    .filter((point) => {
      const key = `${point.latitude.toFixed(5)},${point.longitude.toFixed(5)}`;
      if (seenWaypoints.has(key)) {
        return false;
      }
      seenWaypoints.add(key);
      return true;
    });
}
