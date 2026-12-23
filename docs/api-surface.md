# API Surface

The exact contract is [openapi.json](openapi.json). This page is the short overview.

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

## Error handling (API)

Every error response has the same JSON shape:

```json
{ "timestamp": "...", "status": 409, "error": "Conflict", "code": "EVENT_FULL", "message": "...", "fieldErrors": {}, "traceId": "a1b2c3d4" }
```

| Status | Meaning | Example `code` |
|---|---|---|
| 400 | Invalid input (missing/invalid field, malformed JSON, unknown value) | `VALIDATION_FAILED` (+ `fieldErrors`), `MALFORMED_REQUEST`, `INVALID_PARAMETER`, `INVALID_CONTEXT`, `BAD_REQUEST` |
| 401 | Not signed in or token invalid | `UNAUTHORIZED` |
| 403 | Signed in but not allowed | `FORBIDDEN`, `DRIVER_NOT_APPROVED`, `DRIVER_PROFILE_REQUIRED`, `COMPANY_MEMBERSHIP_REQUIRED`, `OTHER_COMPANY`, `SUBSCRIPTION_REQUIRED` |
| 404 | Record not found | `NOT_FOUND` |
| 409 | Valid request that conflicts with the current state | `EVENT_FULL`, `ALREADY_RESERVED`, `EVENT_PAST`, `EMAIL_IN_USE`, `PLATE_IN_USE`, `TRIP_NOT_STARTED`, `NOT_ENOUGH_SEATS`, `ALREADY_REQUESTED`, `CANDIDATE_EXPIRED`, `CONFLICT` |
| 429 | Too many login attempts | — |
| 500 | Unexpected error (a bug) | `INTERNAL_ERROR` + `traceId` |

Rules for backend code (package `com.startup.social.exception`):

- Throw `BadRequestException`, `UnauthorizedException`, `ForbiddenException`, `NotFoundException` or `ConflictException`.
  An optional first argument sets the `code`: `new ConflictException("EVENT_FULL", "Event capacity is full")`.
- Do **not** throw `IllegalStateException` / `IllegalArgumentException` for user errors: any exception that is not one
  of the classes above is treated as a bug and returns 500.
- Parse enum values from the client with `EnumParam.parse(Type.class, raw, "field")` (unknown value → 400, not 500).
- Database unique-key violations return 409 automatically.
- A 500 response contains only a generic message and a random 8-character `traceId`; no SQL, stack trace, class name,
  path or user data. Search the server log for `traceId=<id>` to find the details. Raw SQL messages are not logged
  for unique-key violations (only the constraint name), because they can contain personal data.

Frontend code should branch on `code`, not on the `message` text (see `apiError()` in `frontend/src/lib/api.ts`).
