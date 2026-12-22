# offer

The route a driver publishes: start, end, seats and the line on the map.

- **Contract:** `RouteOffers`. What it wants to know about passengers and trips, it asks with `RouteBookings` and `RouteTrips`. The parts above answer, so `offer` doesn't know them.
- **Table:** `route_offers`.
- **Needs:** `stop`, `road`, events, and the waiting wishes of passengers.
- **Inside:** `RoutePath` draws and stores the line, `RouteCandidates` builds the choices for the driver.
- **Rules that must stay:** seats never go below the booked ones. The order of the choices is Google's order.
- **To replace it:** delete the classes, keep the three interfaces, and write until `TransportIT` and `RouteOfferTest` are green.
- **Weak:** the line is stored as JSON text. Google is asked while the route is locked, so others on the same route wait.
