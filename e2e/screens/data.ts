import type { Answers, Point } from './stage';

/** What the fake server knows. People and places are made up. */

export const at = ([latitude, longitude]: Point) => `${latitude.toFixed(5)},${longitude.toFixed(5)}`;
const places = (path: Point[]) => path.map(([latitude, longitude]) => ({ latitude, longitude }));

/** Google's short way to write a line. */
export function encode(path: Point[]) {
  let text = '';
  let before: Point = [0, 0];
  for (const point of path) {
    for (const axis of [0, 1] as const) {
      const step = Math.round(point[axis] * 1e5) - Math.round(before[axis] * 1e5);
      let value = step < 0 ? ~(step << 1) : step << 1;
      while (value >= 0x20) {
        text += String.fromCharCode((0x20 | (value & 0x1f)) + 63);
        value >>= 5;
      }
      text += String.fromCharCode(value + 63);
    }
    before = point;
  }
  return text;
}

// The snapped place (on a road) is a little different from the place the person chose.
export const HOME: Point = [38.4702, 27.1103];
export const HOME_CHOSEN: Point = [38.47, 27.11];
export const WORK: Point = [38.4505, 27.2004];
export const WORK_CHOSEN: Point = [38.45, 27.2];
export const PICKUP: Point = [38.471, 27.112];
export const DROPOFF: Point = [38.451, 27.199];
/** Where the driver starts. A passenger must never see it on the map. */
export const DRIVER_START: Point = [38.6, 27.07];

export const PROFILE = {
  id: 1, fullName: 'Deniz Yolcu', email: 'deniz@example.test', phone: '', role: 'USER', activeContext: 'INDIVIDUAL', driverStatus: 'NOT_APPLIED',
  driverRewardProgramEnabled: true, driverRewardPointBalance: 0, driverRewardPointsPerPassenger: 12, subscriptionStatus: 'ACTIVE',
  homeAddress: 'Yalı Mahallesi 1', homePlaceId: 'home-place', homeLatitude: HOME_CHOSEN[0], homeLongitude: HOME_CHOSEN[1], homeSnappedLatitude: HOME[0], homeSnappedLongitude: HOME[1],
  workAddress: 'Kazımdirik 2', workPlaceId: 'work-place', workLatitude: WORK_CHOSEN[0], workLongitude: WORK_CHOSEN[1], workSnappedLatitude: WORK[0], workSnappedLongitude: WORK[1],
};
const NOWHERE = {
  homeAddress: null, homePlaceId: null, homeLatitude: null, homeLongitude: null, homeSnappedLatitude: null, homeSnappedLongitude: null,
  workAddress: null, workPlaceId: null, workLatitude: null, workLongitude: null, workSnappedLatitude: null, workSnappedLongitude: null,
};
export const PROFILE_WITHOUT_PLACES = { ...PROFILE, ...NOWHERE };
export const DRIVER_PROFILE = { ...PROFILE, id: 2, fullName: 'Ada Sürücü', driverStatus: 'APPROVED', driverRewardPointBalance: 340 };

export const MATCH = {
  routeOfferId: 7, activeTripId: 70, driverId: 2, driverName: 'Ada Sürücü', context: 'INDIVIDUAL',
  routeOriginStopId: 1, routeOriginStopName: 'Menemen çevresi', routeOriginLatitude: DRIVER_START[0], routeOriginLongitude: DRIVER_START[1],
  routeDestinationStopId: 2, routeDestinationStopName: 'Bornova', routeDestinationLatitude: 38.44, routeDestinationLongitude: 27.22,
  availableSeats: 3, reservedSeats: 1, remainingSeats: 2, requestedSeats: 1, requestable: true, matchQuality: 'EXCELLENT',
  requestedPickupLatitude: HOME[0], requestedPickupLongitude: HOME[1], requestedDestinationLatitude: WORK[0], requestedDestinationLongitude: WORK[1],
  pickupLatitude: PICKUP[0], pickupLongitude: PICKUP[1], dropoffLatitude: DROPOFF[0], dropoffLongitude: DROPOFF[1],
  pickupWalkMeters: 150, destinationWalkMeters: 1240, walkDistanceSource: 'GOOGLE_WALKING',
  pickupWalkPolyline: encode([HOME, [38.4706, 27.1115], PICKUP]), dropoffWalkPolyline: null,
  pickupPointType: 'BUS_STOP', pickupPointName: 'Bostanlı İskele', dropoffPointType: 'MAIN_STREET', dropoffPointName: null,
  routeDurationSeconds: 1800, routeDistanceMeters: 24000,
  routePath: places([DRIVER_START, [38.52, 27.09], PICKUP, [38.46, 27.15], DROPOFF, [38.44, 27.22]]),
};
export const MATCH_FULL = {
  ...MATCH, routeOfferId: 8, activeTripId: 80, driverId: 3, driverName: 'Can Dolu', requestable: false, rejectionReason: 'NO_SEATS', remainingSeats: 0, matchQuality: 'GOOD', meetOthers: true,
};

export const STOP = { id: 55, name: 'Yolcu sanal durağı', latitude: HOME[0], longitude: HOME[1], stopType: 'VIRTUAL', radiusMeters: 100, active: true };

export const REQUEST = {
  id: 31, routeOfferId: 7, routeContext: 'INDIVIDUAL', status: 'PENDING', driverId: 2, driverName: 'Ada Sürücü', passengerId: 1, passengerName: 'Deniz Yolcu',
  passengerBoarded: false, boardingPin: null, boardingPinRequired: false, activeTripId: null, ownPickup: null,
  routeOriginStopId: 1, routeOriginStopName: 'Menemen çevresi', routeOriginLatitude: DRIVER_START[0], routeOriginLongitude: DRIVER_START[1],
  routeDestinationStopId: 2, routeDestinationStopName: 'Bornova', routeDestinationLatitude: 38.44, routeDestinationLongitude: 27.22,
  originStopId: 3, originStopName: 'Bostanlı İskele', originLatitude: PICKUP[0], originLongitude: PICKUP[1],
  destinationStopId: 4, destinationStopName: 'Sanayi Caddesi', destinationLatitude: DROPOFF[0], destinationLongitude: DROPOFF[1],
  requestedSeats: 1, pickupWalkMeters: 150, destinationWalkMeters: 1240, pickupRouteOffsetMeters: 9000, matchQuality: 'EXCELLENT',
  createdAt: '2026-12-23T07:59:00', driverRewardPointsAwarded: 0, driverRewardPointBalance: 0,
};
export const ACCEPTED = {
  ...REQUEST, status: 'APPROVED', activeTripId: 70, boardingPin: '4821', boardingPinRequired: true,
  driverPlateNumber: '35 TST 001', driverVehicleBrandModel: 'Fiat Egea', driverVehicleColor: 'Beyaz',
};

export const ROUTE = {
  id: 7, context: 'INDIVIDUAL', driverId: 5, driverName: 'Ada Sürücü', companyName: null,
  originStopId: 1, originStopName: 'Ev', originLatitude: HOME[0], originLongitude: HOME[1],
  destinationStopId: 2, destinationStopName: 'İş', destinationLatitude: WORK[0], destinationLongitude: WORK[1],
  departureTime: '2026-12-23T08:05:00', availableSeats: 3, companyOnly: false,
  routeEncodedPolyline: encode([HOME, PICKUP, [38.46, 27.15], DROPOFF, WORK]), routePath: places([HOME, PICKUP, [38.46, 27.15], DROPOFF, WORK]),
  routeDistanceMeters: 12345, routeDurationSeconds: 1500, activeTripId: null, activeForPassengers: false, rewardPointsPerPassenger: 12,
};
export const ACTIVE_ROUTE = { ...ROUTE, activeTripId: 70, activeTripStatus: 'ACTIVE', activeForPassengers: true };

const FAST: Point[] = [HOME, [38.46, 27.15], WORK];
const COAST: Point[] = [HOME, [38.44, 27.13], [38.43, 27.17], WORK];
const NORTH: Point[] = [HOME, [38.49, 27.15], WORK];
export const LINES = { FAST: FAST.map(at), COAST: COAST.map(at), NORTH: NORTH.map(at) };
export const CANDIDATES = [
  { candidateKey: 'coast', label: 'Sahil', routeEncodedPolyline: encode(COAST), routePath: places(COAST), distanceMeters: 15000, durationSeconds: 1920, source: 'GOOGLE', coveredStopCount: 4, coveredStopIds: [], coveredStopNames: [], recommended: false },
  { candidateKey: 'fast', label: 'Hızlı', routeEncodedPolyline: encode(FAST), routePath: places(FAST), distanceMeters: 12345, durationSeconds: 1500, source: 'GOOGLE', coveredStopCount: 6, coveredStopIds: [], coveredStopNames: [], recommended: true },
  { candidateKey: 'north', label: 'Kuzey', routeEncodedPolyline: null, routePath: places(NORTH), distanceMeters: 18000, durationSeconds: 2400, source: 'GOOGLE', coveredStopCount: 2, coveredStopIds: [], coveredStopNames: [], warning: 'Ücretli yol var', recommended: false },
];

export const INTENT = { intentId: 91, passengerId: 9, passengerName: 'Ece Yakın', stopName: 'Alaybey', stopLatitude: 38.465, stopLongitude: 27.13, routeOfferId: 7, distanceMeters: 420 };

const COMMON: Answers = {
  'GET /api/features': {},
  'GET /api/privacy': { legalVersion: '1', termsAcceptedVersion: '1' },
  'GET /api/ratings/pending': [],
  'GET /api/events': [],
  'GET /api/reservations': [],
};
export const PASSENGER_SERVER: Answers = {
  ...COMMON,
  'GET /api/me': PROFILE,
  'GET /api/routes/requests?scope=passenger': [],
  'POST /api/routes/matches': [MATCH, MATCH_FULL],
  'POST /api/intents': { id: 1 },
  'POST /api/stops/suggestions': STOP,
  'POST /api/routes/requests': REQUEST,
  'GET /api/places/reverse': { placeId: 'street', name: '', address: 'Bir Sokak 7', latitude: 0, longitude: 0 },
};
export const DRIVER_SERVER: Answers = {
  ...COMMON,
  'GET /api/me': DRIVER_PROFILE,
  'GET /api/routes/mine': [],
  'GET /api/routes/requests?scope=driver': [],
  'GET /api/drivers/me': { id: 5, status: 'APPROVED', seatCount: 3, companyOnly: false },
  'POST /api/routes/candidates': CANDIDATES,
  'POST /api/routes': ROUTE,
  'POST /api/routes/7/start': { id: 70 },
};
