# live

Where is the car now?

- **Contract:** `LiveTrips`.
- **Table:** none. The last position is only in memory, never in the database.
- **Needs:** `trip`, `offer`, `request`, `road` and push messages.
- **Rules that must stay:** only the driver of this trip can send a position. A position older than 15 minutes counts as unknown.
- **"The driver left the route":** more than 500 m away, for at least 60 seconds and 3 positions, and only after the driver was on the route. One wrong GPS point is not an alarm. Flag: `route-deviation`.
- **To replace it:** delete the classes, keep `LiveTrips`, and write until `LiveTripTest`, `RouteWatchTest`, `LiveLocationIT` and the browser tests are green.
- **Weak:** it works only while the phone of the driver sends positions, and only with one server. Without a Google key the route is a straight line, so there is no alarm.
