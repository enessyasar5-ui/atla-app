# waiting

"I'm here and want to go there. If somebody passes, take me."

- **Contract:** `WaitingPassengers`.
- **Table:** `passenger_intents`.
- **Needs:** `road`, `shared`, and the running trips.
- **Rules that must stay:** a person has one wish at a time, and one driver can take it. The passenger must be near the line of the route and go in the same direction. Until a driver accepts, drivers see only the first name.
- **To replace it:** delete the classes, keep `WaitingPassengers`, and write until `DriverIT`, `ConcurrencyIT` and `RouteFitTest` are green.
- **Weak:** it reads the trips table directly. The wish ends after 2 hours, but the passenger gets no message about it.
