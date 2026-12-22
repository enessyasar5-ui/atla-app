# request

A passenger asks for a seat, the driver says yes, the passenger gets in with a PIN, the ride ends.

- **Contract:** `RideRequests`. It also answers the questions of `offer` about its passengers (`RouteBookings`).
- **Table:** `ride_requests`.
- **Needs:** `match`, `trip`, `offer`, `stop`, and from outside: subscriptions, driver points, invites, push messages.
- **Rules that must stay:** only the passenger sees the PIN. 5 wrong PINs lock it. No points without boarding. No ride without a subscription, except company rides.
- **To replace it:** delete the classes, keep `RideRequests`, and write until `TransportIT`, `ConcurrencyIT`, `AccessControlIT` and `RideRequestTest` are green.
- **Weak:** five older classes still read the table directly (the list is in `ModuleBoundaryTest`). When a whole trip ends, invite points are not given; they are given only when the driver finishes a single ride.
