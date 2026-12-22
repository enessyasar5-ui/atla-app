# API Surface

All protected endpoints require a bearer token from `POST /api/auth/login`.

## Auth

- `POST /api/auth/register`
- `POST /api/auth/login`

## Profile

- `GET /api/me`
- `PATCH /api/me/context`

## Events

- `GET /api/events?context=INDIVIDUAL|COMPANY`
- `GET /api/events/{id}`
- `POST /api/events`

## Reservations

- `POST /api/reservations/events/{eventId}`
- `GET /api/reservations`
- `GET /api/reservations/{id}`

## Payments

- `POST /api/payments/checkout/init?reservationId={id}`
- `POST /api/payments/webhooks/iyzico`

The webhook body is signed (HMAC-SHA256) and has `conversationId`, `status` (`SUCCEEDED` or `FAILED`), `paidPrice` and `providerPaymentId`. `paidPrice` must be the same as the expected amount, or the answer is 409 `PAYMENT_AMOUNT_MISMATCH`. Sending the same message again changes nothing. This is our own format. The iyzico documentation lists no price in its message, so the iyzico adapter must first ask iyzico for the payment details.

## Subscriptions

- `GET /api/subscriptions/plans`
- `POST /api/subscriptions/checkout/init`

## Stops

- `GET /api/stops?context=INDIVIDUAL|COMPANY`
- `POST /api/stops/suggestions`

`POST /api/stops/suggestions` creates a temporary pickup stop at the submitted coordinate. `routeOfferId` is optional and is only used for basic company access validation while the map/routing architecture is being rebuilt.

Transport demo seed data is disabled by default. Set `APP_SEED_TRANSPORT_DEMO_ENABLED=true` only when the old local scenario accounts/routes are needed.

## Places (address search, used by web + mobile)

- `GET /api/places/autocomplete?q=...&sessionToken=...&lat=...&lng=...` → `[{placeId, primaryText, secondaryText}]`
- `GET /api/places/{placeId}?sessionToken=...` → `{placeId, name, address, latitude, longitude}`
- `GET /api/places/reverse?lat=...&lng=...` → `{placeId, name, address, latitude, longitude}`

Server-side proxy to Google Places API (New) + Geocoding API, so mobile apps do not need a Google JS SDK or an embedded key. Reuse one random `sessionToken` from the first keystroke until a suggestion is picked (cheaper Google billing). `q` shorter than 2 chars returns `[]`.

## Routes

- `GET /api/routes?context=INDIVIDUAL|COMPANY`
- `GET /api/routes?context=INDIVIDUAL|COMPANY&activeOnly=true`
- `GET /api/routes/mine`
- `POST /api/routes/preview`
- `POST /api/routes`
- `POST /api/routes/{id}/start`
- `PATCH /api/routes/{id}/seats?availableSeats={count}`
- `PATCH /api/routes/{id}/end`
- `POST /api/routes/matches`
- `POST /api/routes/requests`
- `PATCH /api/routes/requests/{id}/status?status=APPROVED|COMPLETED|REJECTED|CANCELLED`

Route preview, route offer, active trip, and match responses use Google route geometry as the transport source of truth:

- `routeEncodedPolyline`
- `routePath[]` with `{ latitude, longitude }`
- `routeDistanceMeters`
- `routeDurationSeconds`
- `routingProvider`

`POST /api/routes/matches` accepts passenger pickup and destination coordinates, checks only active trips, projects both points onto each active Google route polyline, and returns measured route candidates:

- `pickupWalkMeters`
- `destinationWalkMeters`
- `pickupRouteOffsetMeters`
- `dropoffRouteOffsetMeters`
- `matchQuality`
- `requestable`
- `rejectionReason`

`POST /api/routes/requests` supports either existing stop ids or coordinate-based requests. Coordinate-based requests create temporary route-matched virtual stops and persist the same distance metrics on the ride request.

Active trip fields that remain on route responses:

- `activeTripId`
- `activeTripStatus`
- `activeTripStartedAt`
- `activeForPassengers`

## Drivers

- `GET /api/drivers/me`
- `POST /api/drivers/applications`
- `PATCH /api/drivers/applications/{id}/status?status={value}`
- `POST /api/drivers/me/point-redemptions`

## Admin-like basic entities

- `GET /api/users`
- `GET /api/users/{id}`
- `POST /api/users`
- `GET /api/venues`
- `GET /api/venues/{id}`
- `POST /api/venues`

## Demo flow

1. Login with a seeded account.
2. Read `/api/me`.
3. List events.
4. Create a reservation.
5. Initialize payment or subscription checkout.
6. List stops and routes.
7. Create ride requests or stop suggestions.
