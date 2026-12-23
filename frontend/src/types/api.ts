export type AppMode = 'individual' | 'corporate';
export type ThemeMode = 'light' | 'dark';
export type Language = 'TR' | 'EN';

export interface LoginPayload {
  email: string;
  password: string;
}

export interface RegisterPayload {
  fullName: string;
  phone: string;
  email: string;
  password: string;
  /** İsteğe bağlı davet kodu (özellik: referral) */
  inviteCode?: string;
  /** Koşullar + aydınlatma metni kabulü (zorunlu) ve konum rızası (özellik: privacy) */
  acceptTerms?: boolean;
  acceptLocation?: boolean;
}

export interface LoginResponse {
  token: string;
}

export interface ProfileResponse {
  id: number;
  fullName: string;
  email: string;
  phone: string;
  role: string;
  activeContext: 'INDIVIDUAL' | 'COMPANY';
  companyId?: number;
  companyName?: string;
  department?: string;
  employeeTitle?: string;
  driverStatus: string;
  driverRewardProgramEnabled: boolean;
  driverRewardPointBalance: number;
  driverRewardPointsPerPassenger: number;
  /** Davet/kampanya Atla Puan'ı (özellik: referral) */
  bonusPoints?: number;
  subscriptionStatus: string;
  /** Geçerli aboneliğin bitişi; yoksa null */
  subscriptionEndDate?: string | null;
  homeAddress?: string;
  homePlaceId?: string;
  homeLatitude?: number;
  homeLongitude?: number;
  homeSnappedLatitude?: number;
  homeSnappedLongitude?: number;
  workAddress?: string;
  workPlaceId?: string;
  workLatitude?: number;
  workLongitude?: number;
  workSnappedLatitude?: number;
  workSnappedLongitude?: number;
}

export interface DriverProfileResponse {
  id?: number;
  status: string;
  licenseNumber?: string;
  companyOnly: boolean;
  managedByCompany: boolean;
  rewardProgramEnabled: boolean;
  rewardPointsPerPassenger: number;
  rewardPointBalance: number;
  totalRewardPointsEarned: number;
  totalRewardPointsSpent: number;
  plateNumber?: string;
  seatCount?: number;
  vehicleType?: string;
  insurancePolicyNumber?: string;
  approvalNotes?: string;
  homeAddress?: string;
  homePlaceId?: string;
  homeLatitude?: number;
  homeLongitude?: number;
  homeSnappedLatitude?: number;
  homeSnappedLongitude?: number;
  workAddress?: string;
  workPlaceId?: string;
  workLatitude?: number;
  workLongitude?: number;
  workSnappedLatitude?: number;
  workSnappedLongitude?: number;
}

export interface DriverCommuteLocationPayload {
  homeAddress?: string;
  homePlaceId?: string;
  homeLatitude?: number;
  homeLongitude?: number;
  workAddress?: string;
  workPlaceId?: string;
  workLatitude?: number;
  workLongitude?: number;
}

export interface EventStage {
  id: string;
  title: string;
  venue: string;
  startTime: string;
  endTime?: string;
  note: string;
  transfer?: string;
}

export interface EventPackage {
  id: number;
  name: string;
  description?: string;
  price: number;
  recommended: boolean;
}

export interface EventResponse {
  id: number;
  title: string;
  description: string;
  imageUrl?: string;
  eventDate: string;
  capacity: number;
  prepaidAmount: number;
  venueId?: number;
  venueName?: string;
  companyId?: number;
  companyName?: string;
  context: 'INDIVIDUAL' | 'COMPANY';
  visibility: string;
  paymentMode: string;
  type?: string;
  reservedCount?: number;
  remainingCapacity?: number;
  packages?: EventPackage[];
  highlight?: string;
  chainLabel?: string;
  stages?: EventStage[];
}

export interface VenueResponse {
  id: number;
  name: string;
  address: string;
  contactEmail: string;
  acceptsDriverPoints: boolean;
}

export interface ReservationResponse {
  eventId?: number;
  refundedAmount?: number;
  /** İade hakkı var ama iade henüz gönderilmedi */
  pendingRefundAmount?: number;
  freeCancellation?: boolean;
  id: number;
  status: string;
  createdAt: string;
  userName: string;
  eventTitle: string;
  venueName: string;
  paymentRequired: boolean;
  /** Ödeme için son an; geçince yer açılır */
  payUntil?: string | null;
  amountToPay: number;
  packageId?: number;
  packageName?: string;
  arrivalByCar?: boolean;
}

export interface VirtualStopResponse {
  id?: number;
  name: string;
  stopType: string;
  latitude: number;
  longitude: number;
  radiusMeters: number;
  active: boolean;
  temporaryStop?: boolean;
  createdByUserId?: number;
  companyId?: number;
  companyName?: string;
  eventId?: number;
  eventTitle?: string;
}

export interface RouteGeometryPoint {
  latitude: number;
  longitude: number;
}

export interface RouteOfferResponse {
  id: number;
  context: 'INDIVIDUAL' | 'COMPANY';
  driverId?: number;
  driverName: string;
  companyName?: string | null;
  originStopId: number;
  originStopName: string;
  originLatitude: number;
  originLongitude: number;
  destinationStopId: number;
  destinationStopName: string;
  destinationLatitude: number;
  destinationLongitude: number;
  departureTime: string;
  availableSeats: number;
  companyOnly: boolean;
  routeEncodedPolyline?: string | null;
  routePath?: RouteGeometryPoint[];
  routeDistanceMeters?: number | null;
  routeDurationSeconds?: number | null;
  routingProvider?: string | null;
  routingComputedAt?: string | null;
  coveredStopCount?: number;
  coveredStopIds?: number[];
  routeCandidateSource?: string | null;
  routeCandidateWarning?: string | null;
  activeTripId?: number | null;
  activeTripStatus?: string | null;
  activeTripStartedAt?: string | null;
  activeForPassengers?: boolean;
  driverRewardPointBalance?: number;
  rewardPointsPerPassenger?: number;
  estimatedRewardPoints?: number;
  notes?: string | null;
}

export interface TripSessionResponse {
  id: number;
  routeOfferId: number;
  driverId: number;
  driverName: string;
  status: string;
  startedAt: string;
  endedAt?: string | null;
  context: 'INDIVIDUAL' | 'COMPANY';
  originStopId: number;
  originStopName: string;
  originLatitude: number;
  originLongitude: number;
  destinationStopId: number;
  destinationStopName: string;
  destinationLatitude: number;
  destinationLongitude: number;
  routeEncodedPolyline?: string | null;
  routePath?: RouteGeometryPoint[];
  routeDistanceMeters?: number | null;
  routeDurationSeconds?: number | null;
  routingProvider?: string | null;
  driverRewardPointBalance?: number;
  rewardPointsPerPassenger?: number;
}

export interface RouteDraftPayload {
  context: 'INDIVIDUAL' | 'COMPANY';
  departureTime: string;
  originStopId?: number;
  originLatitude?: number;
  originLongitude?: number;
  originName?: string;
  destinationStopId?: number;
  destinationLatitude?: number;
  destinationLongitude?: number;
  destinationName?: string;
  availableSeats: number;
  companyOnly: boolean;
  eventId?: number;
  notes?: string;
  selectedCandidateKey?: string;
}

export interface RouteCandidatePayload {
  context: 'INDIVIDUAL' | 'COMPANY';
  originStopId?: number;
  originLatitude?: number;
  originLongitude?: number;
  originName?: string;
  destinationStopId?: number;
  destinationLatitude?: number;
  destinationLongitude?: number;
  destinationName?: string;
  availableSeats?: number;
  companyOnly?: boolean;
}

export interface RouteCandidateResponse {
  candidateKey: string;
  label: string;
  routeEncodedPolyline?: string | null;
  routePath?: RouteGeometryPoint[];
  distanceMeters?: number | null;
  durationSeconds?: number | null;
  source: string;
  coveredStopCount: number;
  coveredStopIds: number[];
  coveredStopNames: string[];
  warning?: string | null;
  /** Google'ın önerdiği rota — varsayılan seçili gelir, diğerleri haritada silik çizilir */
  recommended?: boolean;
}

/** /api/places/autocomplete öneri satırı */
export interface PlaceSuggestion {
  placeId: string;
  primaryText: string;
  secondaryText: string;
}

/** /api/places/{id} ve /api/places/reverse cevabı */
export interface PlaceResult {
  placeId: string;
  name: string;
  address: string;
  latitude: number;
  longitude: number;
}

export interface RoutePreviewPayload {
  context: 'INDIVIDUAL' | 'COMPANY';
  originStopId: number;
  destinationStopId: number;
}

export interface RouteOfferCreatePayload extends RouteDraftPayload {}

export interface RoutePreviewResponse {
  context?: 'INDIVIDUAL' | 'COMPANY';
  departureTime?: string;
  availableSeats?: number;
  companyOnly?: boolean;
  originStopId?: number;
  originStopName?: string;
  originLatitude?: number;
  originLongitude?: number;
  destinationStopId?: number;
  destinationStopName?: string;
  destinationLatitude?: number;
  destinationLongitude?: number;
  routeEncodedPolyline?: string | null;
  routePath?: RouteGeometryPoint[];
  routeDistanceMeters?: number | null;
  routeDurationSeconds?: number | null;
  routingProvider?: string | null;
}

export interface RouteMatchPayload {
  context: 'INDIVIDUAL' | 'COMPANY';
  pickupLatitude: number;
  pickupLongitude: number;
  destinationLatitude: number;
  destinationLongitude: number;
  requestedSeats?: number;
  maxPickupWalkMeters?: number;
  maxDestinationWalkMeters?: number;
}

export interface RouteMatchResponse {
  routeOfferId: number;
  activeTripId: number;
  driverId: number;
  driverName: string;
  context: 'INDIVIDUAL' | 'COMPANY';
  activeTripStartedAt?: string;
  routeOriginStopId: number;
  routeOriginStopName: string;
  routeOriginLatitude: number;
  routeOriginLongitude: number;
  routeDestinationStopId: number;
  routeDestinationStopName: string;
  routeDestinationLatitude: number;
  routeDestinationLongitude: number;
  availableSeats: number;
  reservedSeats: number;
  remainingSeats: number;
  requestedSeats: number;
  requestable: boolean;
  rejectionReason?: string | null;
  meetOthers?: boolean;
  matchQuality: 'EXCELLENT' | 'GOOD' | 'FAIR' | 'FAR' | 'WRONG_DIRECTION' | 'UNAVAILABLE' | string;
  requestedPickupLatitude: number;
  requestedPickupLongitude: number;
  requestedDestinationLatitude: number;
  requestedDestinationLongitude: number;
  pickupLatitude?: number;
  pickupLongitude?: number;
  dropoffLatitude?: number;
  dropoffLongitude?: number;
  pickupWalkMeters?: number;
  destinationWalkMeters?: number;
  /** GOOGLE_WALKING = gerçek yaya rotası, STRAIGHT_LINE = kuş uçuşu */
  walkDistanceSource?: 'GOOGLE_WALKING' | 'STRAIGHT_LINE';
  /** Yaya rotası çizgileri (Google encoded polyline) */
  pickupWalkPolyline?: string | null;
  dropoffWalkPolyline?: string | null;
  /** BUS_STOP = ESHOT durağı, MAIN_STREET = ana cadde, SIDE_STREET = ara sokak */
  pickupPointType?: 'BUS_STOP' | 'MAIN_STREET' | 'SIDE_STREET';
  pickupPointName?: string | null;
  dropoffPointType?: 'BUS_STOP' | 'MAIN_STREET' | 'SIDE_STREET';
  dropoffPointName?: string | null;
  pickupRouteOffsetMeters?: number;
  dropoffRouteOffsetMeters?: number;
  pickupSnapProvider?: string;
  destinationSnapProvider?: string;
  pickupSnappedToRoad?: boolean;
  destinationSnappedToRoad?: boolean;
  routeEncodedPolyline?: string | null;
  routePath?: RouteGeometryPoint[];
  routeDistanceMeters?: number | null;
  routeDurationSeconds?: number | null;
  routingProvider?: string | null;
}

export interface RideRequestCreatePayload {
  routeOfferId: number;
  requestedSeats: number;
  originStopId?: number;
  destinationStopId?: number;
  pickupLatitude?: number;
  pickupLongitude?: number;
  destinationLatitude?: number;
  destinationLongitude?: number;
  pickupName?: string;
  destinationName?: string;
  maxPickupWalkMeters?: number;
  maxDestinationWalkMeters?: number;
  /** Tam işaretlenen noktada binme isteği (özellik: own-stop) */
  ownPickup?: boolean;
  ownPickupConfirmed?: boolean;
}

export type RideRequestScope = 'driver' | 'passenger';

export interface RideRequestResponse {
  id: number;
  routeOfferId: number;
  /** Biniş yerini yolcu seçtiyse ALLOWED ya da DOUBTFUL (özellik: own-stop) */
  ownPickup?: 'ALLOWED' | 'DOUBTFUL' | null;
  /** Yolcu biniş onayı verdi mi (sunucu belirler). */
  passengerBoarded?: boolean;
  /** Yalnızca yolcuya gelir (özellik: boarding-pin) */
  boardingPin?: string | null;
  boardingPinRequired?: boolean;
  /** Rotada aktif yolculuk varsa ID'si — canlı konum kanalı için (sunucu belirler). */
  activeTripId?: number | null;
  routeContext: 'INDIVIDUAL' | 'COMPANY';
  routeDepartureTime?: string;
  companyName?: string | null;
  status: string;
  driverId?: number;
  driverName: string;
  driverPlateNumber?: string | null;
  driverVehicleType?: string | null;
  driverVehicleBrandModel?: string | null;
  driverVehicleColor?: string | null;
  passengerId?: number;
  passengerName: string;
  routeOriginStopId: number;
  routeOriginStopName: string;
  routeOriginLatitude: number;
  routeOriginLongitude: number;
  routeDestinationStopId: number;
  routeDestinationStopName: string;
  routeDestinationLatitude: number;
  routeDestinationLongitude: number;
  originStopId: number;
  originStopName: string;
  originLatitude: number;
  originLongitude: number;
  destinationStopId: number;
  destinationStopName: string;
  destinationLatitude: number;
  destinationLongitude: number;
  requestedSeats: number;
  requestedPickupLatitude?: number;
  requestedPickupLongitude?: number;
  requestedDestinationLatitude?: number;
  requestedDestinationLongitude?: number;
  pickupWalkMeters?: number;
  destinationWalkMeters?: number;
  pickupRouteOffsetMeters?: number;
  dropoffRouteOffsetMeters?: number;
  matchQuality?: string;
  matchProvider?: string;
  createdAt: string;
  driverRewardPointsAwarded: number;
  driverRewardPointBalance: number;
}

export interface StopSuggestionPayload {
  name: string;
  latitude: number;
  longitude: number;
  routeOfferId?: number;
  reason: string;
}

export interface PackageOption {
  id: string;
  name: string;
  detail: string;
  price: number;
  recommended?: boolean;
}

export interface PassengerIntentRequestPayload {
  pickupLatitude: number;
  pickupLongitude: number;
  dropoffLatitude: number;
  dropoffLongitude: number;
  context: 'INDIVIDUAL' | 'COMPANY';
}

export interface PassengerIntentResponse {
  id: number;
  pickupLatitude: number;
  pickupLongitude: number;
  dropoffLatitude: number;
  dropoffLongitude: number;
  snappedPickupLatitude?: number | null;
  snappedPickupLongitude?: number | null;
  snappedDropoffLatitude?: number | null;
  snappedDropoffLongitude?: number | null;
  matchedRouteOfferId?: number | null;
  status: string;
  context: 'INDIVIDUAL' | 'COMPANY';
  createdAt: string;
  expiresAt?: string | null;
}

/** Dinamik eşleştirme: rota üstünde beliren yakın yolcu (WebSocket push). */
export interface DriverPassengerIntent {
  intentId: number;
  passengerId: number;
  passengerName: string;
  virtualStopId?: number | null;
  stopName: string;
  stopLatitude: number;
  stopLongitude: number;
  routeOfferId: number;
  distanceMeters: number;
}
