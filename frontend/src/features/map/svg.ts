import { clamp, type LatLng } from '../../lib/geo';
import { type RouteGeometryPoint } from '../../types/api';

const passengerBounds = {
  minLatitude: 38.37,
  maxLatitude: 38.62,
  minLongitude: 26.82,
  maxLongitude: 27.28,
};

export function passengerPointToSvg(point: LatLng) {
  const x = ((point.longitude - passengerBounds.minLongitude)
    / (passengerBounds.maxLongitude - passengerBounds.minLongitude)) * 100;
  const y = ((passengerBounds.maxLatitude - point.latitude)
    / (passengerBounds.maxLatitude - passengerBounds.minLatitude)) * 100;

  return {
    x: clamp(x, 4, 96),
    y: clamp(y, 4, 96),
  };
}

export function svgToPassengerPoint(x: number, y: number) {
  return {
    latitude: passengerBounds.maxLatitude
      - (y / 100) * (passengerBounds.maxLatitude - passengerBounds.minLatitude),
    longitude: passengerBounds.minLongitude
      + (x / 100) * (passengerBounds.maxLongitude - passengerBounds.minLongitude),
  };
}

function routeBounds(points: RouteGeometryPoint[]) {
  const latitudes = points.map((point) => point.latitude);
  const longitudes = points.map((point) => point.longitude);
  const minLatitude = Math.min(...latitudes);
  const maxLatitude = Math.max(...latitudes);
  const minLongitude = Math.min(...longitudes);
  const maxLongitude = Math.max(...longitudes);
  const latitudePadding = Math.max((maxLatitude - minLatitude) * 0.18, 0.002);
  const longitudePadding = Math.max((maxLongitude - minLongitude) * 0.18, 0.002);

  return {
    minLatitude: minLatitude - latitudePadding,
    maxLatitude: maxLatitude + latitudePadding,
    minLongitude: minLongitude - longitudePadding,
    maxLongitude: maxLongitude + longitudePadding,
  };
}

function projectRoutePoint(point: RouteGeometryPoint, bounds: ReturnType<typeof routeBounds>) {
  return {
    x: ((point.longitude - bounds.minLongitude) / (bounds.maxLongitude - bounds.minLongitude)) * 100,
    y: ((bounds.maxLatitude - point.latitude) / (bounds.maxLatitude - bounds.minLatitude)) * 100,
  };
}

export function routePolyline(points: RouteGeometryPoint[]) {
  if (points.length < 2) {
    return '';
  }

  const bounds = routeBounds(points);
  return points
    .map((point) => {
      const projected = projectRoutePoint(point, bounds);
      return `${projected.x.toFixed(2)},${projected.y.toFixed(2)}`;
    })
    .join(' ');
}

export function routeMarker(point: LatLng, points: RouteGeometryPoint[]) {
  const bounds = routeBounds(points);
  return projectRoutePoint(point, bounds);
}
