import { clamp } from '../../lib/geo';
import { useT } from '../../lib/i18n';
import { type RideRequestResponse, type RouteCandidateResponse, type RouteMatchResponse, type RouteOfferResponse } from '../../types/api';
import { routeMapMarkerPoints, routeMapPlan } from './route-plan';
import { routeMarker, routePolyline } from './svg';

export function FallbackRouteMap({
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
  const t = useT();
  const plan = routeMapPlan({ route, requests, candidate, match });
  const routePoints = plan?.path ?? [];
  const markerPoints = plan ? routeMapMarkerPoints(plan) : [];

  return (
    <div className="overflow-hidden rounded-[24px] border border-[var(--kenar)] bg-[var(--kart)]">
      <svg className="h-[270px] w-full" viewBox="0 0 100 100" preserveAspectRatio="none">
        <rect width="100" height="100" fill="var(--kart)" />
        <path d="M0 23 H100 M0 48 H100 M0 73 H100 M22 0 V100 M49 0 V100 M76 0 V100" stroke="var(--kenar)" strokeWidth="0.6" />
        <path d="M5 90 C20 65 27 72 45 48 S69 23 95 12" stroke="var(--kenar)" strokeWidth="6" fill="none" strokeLinecap="round" opacity="0.42" />

        {routePoints.length >= 2 ? (
          <polyline
            points={routePolyline(routePoints)}
            fill="none"
            stroke="var(--ana)"
            strokeWidth="2.4"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        ) : (
          <path d="M12 78 C30 40 51 64 88 20" stroke="var(--ana)" strokeWidth="2.4" fill="none" strokeLinecap="round" />
        )}

        {routePoints.length >= 2
          ? markerPoints
            .filter((marker) => marker.kind === 'origin' || marker.kind === 'destination')
            .map((marker) => {
              const markerPosition = routeMarker(marker.point, routePoints);
              const fill = marker.kind === 'origin' ? 'var(--corp-accent)' : 'var(--ikincil)';
              return (
                <g key={marker.id}>
                  <circle cx={markerPosition.x} cy={markerPosition.y} r="3.2" fill={fill} />
                  <text x={markerPosition.x} y={markerPosition.y + 1.3} textAnchor="middle" fontSize="3.5" fontWeight="700" fill="white">
                    {marker.label}
                  </text>
                </g>
              );
            })
          : null}

        {routePoints.length >= 2
          ? markerPoints
            .filter((marker) => marker.kind === 'stop' || marker.kind === 'cluster')
            .map((marker) => {
              const pickup = routeMarker(marker.displayPoint, routePoints);
              const labelX = clamp(pickup.x + 5, 10, 77);
              const labelY = clamp(pickup.y - 5, 9, 88);
            return (
              <g key={marker.id}>
                <circle cx={pickup.x} cy={pickup.y} r="7.2" fill="var(--ana)" opacity="0.22" />
                <circle cx={pickup.x} cy={pickup.y} r="4.6" fill="var(--ana)" stroke="white" strokeWidth="0.7" />
                <text x={pickup.x} y={pickup.y + 1.5} textAnchor="middle" fontSize="4.2" fontWeight="700" fill="white">
                  {marker.label}
                </text>
                <rect x={labelX} y={labelY - 4.8} width="21" height="8" rx="3.2" fill="var(--kart)" stroke="var(--kenar)" opacity="0.96" />
                <text x={labelX + 10.5} y={labelY + 0.7} textAnchor="middle" fontSize="3.4" fontWeight="700" fill="var(--baslik)">
                  {marker.kind === 'cluster' ? t('{count} durak', { count: marker.count ?? 0 }) : t('Durak {n}', { n: marker.label })}
                </text>
              </g>
            );
          })
          : null}
      </svg>
    </div>
  );
}
