# match

**Purpose.** The passenger has two points and wants to know: which driver fits, where do I get in, and how far do I walk?

## How it should work

1. Look at every running trip that the passenger is allowed to see.
2. Choose the pickup and drop-off on the visible part of the route: first a bus stop, then a main street, then a side street.
3. Measure the real walk with Google. If there is no answer, use the straight line.
4. An impossible match stays in the list with a reason. Possible ones come first, then the shorter walk.
5. The usual driver is last. A driver the passenger rides with too often is only shown when no other driver fits.

## Contract

- **Java:** `Matches`
- **HTTP:** `POST /api/routes/matches`, `POST /api/routes/{id}/own-stop`, `POST /api/stops/suggestions`
- **Table:** none. Every search is calculated again.
- **Flag:** `own-stop`
- **Reasons:** `NO_SEATS`, `PICKUP_TOO_FAR`, `DESTINATION_TOO_FAR`, `ROUTE_ORDER_MISMATCH`, `NO_SAFE_STOP_POINT`, `ROUTE_GEOMETRY_MISSING`
- **Errors:** `OWN_STOP_FORBIDDEN`, `OWN_STOP_NEEDS_CONFIRMATION`
- **Needs:** `trip`, `offer`, `stop`, `road`, `shared`, `objection`, `waiting`, `pairing`, `feature/hazard`
- **Inside:** `MatchService` (which drivers), `RouteFinder` (does one route fit), `StopRules` (where a car may stop), `NearbyDrivers` (tell drivers who pass)

## Must stay true

- Search and request give the same stop: `TransportIT`
- Only `RouteOffers.viewForOthers` is used, never the full line. With the full line, a passenger could find the driver's home by asking about many points: `DriverHomeIT`
- A forbidden place stays forbidden, also with a confirmation: `OwnStopIT`

## Delete and rewrite when

- search and request disagree,
- it is too slow with many drivers. It looks at the trips one by one, and that is the design, not a small mistake.

## Don't delete when

- "The car stops at a bad place": the place is chosen by `StopPointSelector` in `transport/road`.
- "A good place is refused": see `transport/road` (rules), `transport/objection` (exceptions) or `feature/hazard` (reports of drivers).
- "A neighbour of the driver finds nothing": the area around the home is closed for pickups on purpose. This is a decision about privacy, so ask the owner.
- "Everything is refused at night": `NightRule` makes the walk shorter.

## Known gaps

- There is no "my own stop" for the drop-off.
- The search reads all running trips.
