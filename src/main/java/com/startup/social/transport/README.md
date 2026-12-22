# transport

A driver goes to work anyway, a passenger comes along. This package has eleven parts:

```
live -> request -> match -> trip -> offer -> stop
                      \________________________/
                         road      shared
```

An arrow means "may use". The other direction is not allowed, and `ModuleBoundaryTest` checks it.

| Part | Question | Contract | Table |
|---|---|---|---|
| [live](live/README.md) | Where is the car now? | `LiveTrips` | none |
| [request](request/README.md) | Who rides along, and did they get in? | `RideRequests` | `ride_requests` |
| [match](match/README.md) | Which driver fits, and where do I get in? | `Matches` | none |
| [trip](trip/README.md) | Is the driver on the road now? | `Trips` | `trip_sessions` |
| [offer](offer/README.md) | Which way does the driver go, with how many seats? | `RouteOffers` | `route_offers` |
| [stop](stop/README.md) | Which stops can this person use? | `Stops` | `virtual_stops`, `stop_suggestions` |
| [road](road/README.md) | Can a car stop here? | `RoadRules`, `RouteGeometryService`, `RoadSnapService` | none |
| [objection](objection/README.md) | Is a "no" for this place a mistake? | `StopObjections` | `stop_objections` |
| [waiting](waiting/README.md) | Who stands on the way and wants a ride? | `WaitingPassengers` | `passenger_intents` |
| [pairing](pairing/README.md) | Who can ride with whom? | `Pairing` | `user_blocks` |
| shared | Is this an approved driver, in which company? | `People`, `Inputs` | none |

`TransportIT` tests all of it from the outside, with HTTP only.

**Every change of a route takes its turn:** call `RouteOffers.lock` first and read the ride after that (`ConcurrencyIT`).
