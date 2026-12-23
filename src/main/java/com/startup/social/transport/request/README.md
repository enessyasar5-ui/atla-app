# request

**Purpose.** A passenger asks for a seat and gets into the right car. The driver earns points only for a person who really got in.

## How it should work

1. The passenger sends two points. The ride is `PENDING`, and the seat is already held.
2. The driver says yes (`APPROVED`) or no (`REJECTED`). With the yes, the passenger gets a 4-digit PIN and sees the exact start of the route.
3. The driver types the PIN. Now the passenger is on board.
4. The ride ends (`COMPLETED`). Only now the driver gets points, and only if the passenger was on board.
5. If the passenger doesn't come: the driver presses "wait", and after 3 minutes "no-show" is possible.

## Contract

- **Java:** `RideRequests` (all actions), `RideLookup` (read only, for ratings and safety). It answers `RouteBookings` for `offer` and `SharedRides` for `pairing`.
- **HTTP:** `/api/routes/requests` and below, `POST /api/intents/{id}/accept`
- **Table:** `ride_requests`
- **Flag:** `boarding-pin`. When it is off, the passenger confirms the boarding.
- **Errors:** `TRIP_NOT_STARTED`, `ALREADY_REQUESTED`, `NOT_ENOUGH_SEATS`, `SUBSCRIPTION_REQUIRED`, `MEET_OTHERS`, `NOT_AVAILABLE`, `WRONG_PIN`, `PIN_LOCKED`, `WAIT_NOT_OVER`
- **Needs:** `account`, `match`, `trip`, `offer`, `stop`, `road`, `shared`, `pairing`, `waiting`, `subscription`, `driver`, `feature/referral`, `feature/push`
- **Inside:** `RideRequestService` (ask, answer, finish), `RideStops` (where the passenger gets in and out), `Boarding` (PIN, waiting, no-show), `RideViews` (who sees what), `Rides` (the only way to lock a request)

## Must stay true

- The last seat goes to one person, and points are given once: `ConcurrencyIT`
- Only the passenger sees the PIN: `TransportIT`
- Five wrong PINs lock it: `AccessControlIT`
- Without boarding there are no points: `TransportIT`
- Before the yes and after the ride, the passenger sees only the area of the driver's home: `DriverHomeIT`
- Lock the route first (`RouteOffers.lock`), then read the ride. The order itself is not tested, `ConcurrencyIT` tests what it protects.

## Delete and rewrite when

- a ride can go from one state to another that is not in the list above,
- seats or points are wrong in a new way, and `ConcurrencyIT` can show it.

## Don't delete when

- "The request is refused, but the search showed the driver": search and request use one calculation in `transport/match`. Look there.
- "The passenger pays and still can't ask": the answer comes from `subscription`.
- "The same driver is refused": this is a rule of `transport/pairing`, not an error.
- "The driver waits longer than 3 minutes" or "the PIN is annoying": the code does what the contract says. Change the contract and its test first.

## Known gaps

- An approved driver can't be a passenger in the app.
- `TopicSubscriptionGuard` still reads the table directly.
