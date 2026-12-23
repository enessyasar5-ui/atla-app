# offer

**Purpose.** A driver says: I go this way, at this time, with this many free seats.

## How it should work

1. The driver chooses two points and gets the possible ways in the order of Google.
2. The chosen way is saved with its line, its road steps and the places where a car can't stop.
3. When a passenger is accepted, the line is drawn again through the pickup.
4. Everybody else sees the route without the driver's home: an area of about 550 x 430 m and a line that starts after it.

## Contract

- **Java:** `RouteOffers`. It asks other modules with `RouteBookings` (passengers) and `RouteTrips` (running trips).
- **HTTP:** `GET /api/routes`, `GET /api/routes/mine`, `POST /api/routes`, `PATCH /api/routes/{id}/seats`, `POST /api/routes/preview`, `POST /api/routes/candidates`, `GET /api/events/{id}/rides`
- **Table:** `route_offers`
- **Flag:** `event-rides`
- **Errors:** `CANDIDATE_EXPIRED`, `DRIVER_PROFILE_REQUIRED`, `DRIVER_NOT_APPROVED`
- **Needs:** `account`, `stop`, `road`, `pairing`, `waiting`, `event`, `shared`
- **Inside:** `RoutePath` (the line), `RouteCandidates` (the choices), `RouteViews` and `HomeArea` (who sees what), `RouteResponses` (the answer for the screen)

## Must stay true

- Seats never go below the booked ones: `TransportIT`
- The home can't be found with any field: not with the line, the distance, the stop number or the offset: `DriverHomeIT`, `HomeAreaTest`
- The area comes from a fixed grid. A circle around the home would give the home away, because the middle is the home: `HomeAreaTest`
- The saved workplace is not hidden, the passenger gets out there: `DriverHomeIT`. The place of an event is not hidden either (not tested).

## Delete and rewrite when

- the saved line and the real route are different after a change of passengers,
- a new field in the answer shows the home and `RouteViews` can't cover it.

## Don't delete when

- "The line is straight": there is no Google key, or the daily limit is reached. Look at `GoogleApiBudget`.
- "Only one way is offered": Google returned one. On Windows it can also be the certificate store.
- "The start on the map is wrong": a passenger who isn't accepted sees the middle of an area. This is correct.

## Known gaps

- Google is asked while the route is locked.
- The line is JSON text in the table.
