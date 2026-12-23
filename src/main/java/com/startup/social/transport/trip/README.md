# trip

**Purpose.** To know if a driver is on the road now. Only then can somebody ask for a seat.

## How it should work

1. The driver starts a saved route. The trip is `STARTED`.
2. Passengers who wait on the way are shown to the driver.
3. The driver ends it. People on board get `COMPLETED`, open requests get `CANCELLED`.

## Contract

- **Java:** `Trips`. It answers `RouteTrips` for `offer`.
- **HTTP:** `POST /api/routes/{id}/start`, `PATCH /api/routes/{id}/end`
- **Table:** `trip_sessions`
- **Errors:** `TRIP_ALREADY_ACTIVE`, `NO_ACTIVE_TRIP`
- **Needs:** `account`, `offer`, `waiting`, `shared`

## Must stay true

- One driver has one running trip, and starting again changes nothing: `TransportIT`
- After the end, no request is open: `TransportIT`, `TripTest`

## Delete and rewrite when

- a trip stays open after the driver ended it, or one driver has two trips.

## Don't delete when

- "The passenger gets no points or the driver gets none": see `driver` and the boarding in `transport/request`.
- "The car doesn't move on the map": see `transport/live`.
- "The trip is still open the next day": the contract has no automatic end. Add it to the contract first.

## Known gaps

- A forgotten trip never ends by itself.
- Two routes of one driver, started at the same moment, are not tested.
- `TopicSubscriptionGuard` and `WaitingService` read the table directly.
