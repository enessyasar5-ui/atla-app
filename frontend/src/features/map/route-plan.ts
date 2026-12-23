import { dedupeRouteWaypoints, distanceBetweenMeters, isSameCoordinate, type LatLng, offsetDisplayPoint, pathWithRequiredWaypoints } from '../../lib/geo';
import { t } from '../../lib/i18n';
import { stopDistanceLabel } from '../../lib/ride-labels';
import { type RideRequestResponse, type RouteCandidateResponse, type RouteMatchResponse, type RouteOfferResponse } from '../../types/api';

type RouteMapStopMarker = {
  id: string;
  sequence: number;
  label: string;
  title: string;
  subtitle: string;
  point: LatLng;
  displayPoint: LatLng;
  offset: number;
  count?: number;
};

type RouteMapMarkerPoint = {
  id: string;
  kind: 'origin' | 'destination' | 'stop' | 'cluster';
  label: string;
  title: string;
  subtitle?: string;
  point: LatLng;
  displayPoint: LatLng;
  count?: number;
};

function sortedApprovedRequests(requests: RideRequestResponse[]) {
  return requests
    .filter((request) => request.status === 'APPROVED')
    .slice()
    .sort((left, right) => (left.pickupRouteOffsetMeters ?? 0) - (right.pickupRouteOffsetMeters ?? 0));
}

function buildRouteStopMarkers(requests: RideRequestResponse[], destination: LatLng): RouteMapStopMarker[] {
  const baseMarkers = sortedApprovedRequests(requests)
    .filter((request) => !isSameCoordinate({
      latitude: request.originLatitude,
      longitude: request.originLongitude,
    }, destination))
    .map((request, index) => ({
      id: `stop-${request.id}`,
      sequence: index + 1,
      label: String(index + 1),
      title: t('Durak {n}', { n: index + 1 }),
      subtitle: `${request.passengerName} · ${stopDistanceLabel(request.pickupWalkMeters)}`,
      point: {
        latitude: request.originLatitude,
        longitude: request.originLongitude,
      },
      displayPoint: {
        latitude: request.originLatitude,
        longitude: request.originLongitude,
      },
      offset: request.pickupRouteOffsetMeters ?? index,
    }));

  const groups: RouteMapStopMarker[][] = [];
  baseMarkers.forEach((marker) => {
    const group = groups.find((candidate) => distanceBetweenMeters(candidate[0].point, marker.point) < 35);
    if (group) {
      group.push(marker);
    } else {
      groups.push([marker]);
    }
  });

  return groups.flatMap((group) => {
    if (group.length >= 4) {
      const averagePoint = group.reduce((accumulator, marker) => ({
        latitude: accumulator.latitude + marker.point.latitude / group.length,
        longitude: accumulator.longitude + marker.point.longitude / group.length,
      }), { latitude: 0, longitude: 0 });
      return [{
        id: `cluster-${group.map((marker) => marker.sequence).join('-')}`,
        sequence: group[0].sequence,
        label: String(group.length),
        title: t('{count} durak', { count: group.length }),
        subtitle: t('Durak {from}-{to}', { from: group[0].sequence, to: group[group.length - 1].sequence }),
        point: averagePoint,
        displayPoint: averagePoint,
        offset: group[0].offset,
        count: group.length,
      }];
    }

    return group.map((marker, index) => ({
      ...marker,
      displayPoint: offsetDisplayPoint(marker.point, index, group.length),
    }));
  });
}

function pickupRouteWaypoints(requests: RideRequestResponse[], destination: LatLng) {
  return dedupeRouteWaypoints(sortedApprovedRequests(requests).map((request) => ({
    latitude: request.originLatitude,
    longitude: request.originLongitude,
    offset: request.pickupRouteOffsetMeters ?? 0,
  })), destination);
}

export function googleMapsRouteUrl(route: RouteOfferResponse, requests: RideRequestResponse[]) {
  const destination = {
    latitude: route.destinationLatitude,
    longitude: route.destinationLongitude,
  };
  const waypoints = pickupRouteWaypoints(requests, destination)
    .map((point) => `${point.latitude},${point.longitude}`);

  const params = new URLSearchParams({
    api: '1',
    origin: `${route.originLatitude},${route.originLongitude}`,
    destination: `${route.destinationLatitude},${route.destinationLongitude}`,
    travelmode: 'driving',
  });

  if (waypoints.length > 0) {
    params.set('waypoints', waypoints.join('|'));
  }

  return `https://www.google.com/maps/dir/?${params.toString()}`;
}

export function routeMapPlan({
  route,
  requests = [],
  candidate,
  match,
}: {
  route?: RouteOfferResponse;
  requests?: RideRequestResponse[];
  candidate?: RouteCandidateResponse;
  match?: RouteMatchResponse;
}) {
  if (candidate?.routePath && candidate.routePath.length >= 2) {
    return {
      origin: candidate.routePath[0],
      destination: candidate.routePath[candidate.routePath.length - 1],
      waypoints: [],
      stopMarkers: [],
      path: candidate.routePath,
      encodedPolyline: candidate.routeEncodedPolyline ?? null,
    };
  }

  if (route) {
    const origin = {
      latitude: route.originLatitude,
      longitude: route.originLongitude,
    };
    const destination = {
      latitude: route.destinationLatitude,
      longitude: route.destinationLongitude,
    };
    const waypoints = pickupRouteWaypoints(requests, destination);
    const stopMarkers = buildRouteStopMarkers(requests, destination);
    return {
      origin,
      destination,
      waypoints,
      stopMarkers,
      path: pathWithRequiredWaypoints(route.routePath, origin, waypoints, destination),
      encodedPolyline: route.routeEncodedPolyline ?? null,
    };
  }

  if (match) {
    const destination = {
      latitude: match.routeDestinationLatitude,
      longitude: match.routeDestinationLongitude,
    };
    const waypoints = [
      match.pickupLatitude && match.pickupLongitude
        ? {
          latitude: match.pickupLatitude,
          longitude: match.pickupLongitude,
          offset: match.pickupRouteOffsetMeters ?? 0,
        }
        : null,
      match.dropoffLatitude && match.dropoffLongitude
        ? {
          latitude: match.dropoffLatitude,
          longitude: match.dropoffLongitude,
          offset: match.dropoffRouteOffsetMeters ?? match.pickupRouteOffsetMeters ?? 0,
        }
        : null,
    ].filter((point): point is LatLng & { offset: number } => point !== null);

    return {
      origin: {
        latitude: match.routeOriginLatitude,
        longitude: match.routeOriginLongitude,
      },
      destination,
      waypoints: dedupeRouteWaypoints(waypoints, destination),
      stopMarkers: match.pickupLatitude && match.pickupLongitude
        ? [{
          id: `match-${match.routeOfferId}`,
          sequence: 1,
          label: '1',
          title: t('Durak {n}', { n: 1 }),
          subtitle: `${match.driverName} · ${stopDistanceLabel(match.pickupWalkMeters)}`,
          point: {
            latitude: match.pickupLatitude,
            longitude: match.pickupLongitude,
          },
          displayPoint: {
            latitude: match.pickupLatitude,
            longitude: match.pickupLongitude,
          },
          offset: match.pickupRouteOffsetMeters ?? 0,
        }]
        : [],
      path: match.routePath && match.routePath.length >= 2
        ? match.routePath
        : [
          {
            latitude: match.routeOriginLatitude,
            longitude: match.routeOriginLongitude,
          },
          ...dedupeRouteWaypoints(waypoints, destination),
          destination,
        ],
      encodedPolyline: match.routeEncodedPolyline ?? null,
    };
  }

  return null;
}

export function routeMapMarkerPoints(plan: NonNullable<ReturnType<typeof routeMapPlan>>): RouteMapMarkerPoint[] {
  return [
    {
      id: 'origin',
      kind: 'origin',
      label: 'A',
      title: t('Kalkis'),
      point: plan.origin,
      displayPoint: plan.origin,
    },
    ...plan.stopMarkers.map((marker) => ({
      id: marker.id,
      kind: marker.count ? 'cluster' as const : 'stop' as const,
      label: marker.label,
      title: marker.title,
      subtitle: marker.subtitle,
      point: marker.point,
      displayPoint: marker.displayPoint,
      count: marker.count,
    })),
    {
      id: 'destination',
      kind: 'destination',
      label: 'B',
      title: t('Varis'),
      point: plan.destination,
      displayPoint: plan.destination,
    },
  ];
}
