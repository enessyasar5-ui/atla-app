import type { RideRequestResponse } from '../../types/api';

export function canCancelRideRequest(request: RideRequestResponse) {
  return request.status === 'PENDING' || request.status === 'APPROVED';
}
