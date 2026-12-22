# trip

The driver starts, the driver arrives.

- **Contract:** `Trips`. It also tells `offer` which routes are on the road (`RouteTrips`).
- **Table:** `trip_sessions`.
- **Needs:** `offer`, and the waiting wishes of passengers (`PassengerIntentService`).
- **Rules that must stay:** a driver has one active trip. When a trip ends, every open request is closed.
- **To replace it:** delete the classes, keep `Trips`, and write until `TransportIT` and `TripTest` are green.
- **Weak:** five older classes still read the table directly. Two routes of the same driver started at the same moment are not tested yet.
