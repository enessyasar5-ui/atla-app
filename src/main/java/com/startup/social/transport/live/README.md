# live

**Purpose.** The passenger sees the car coming, and hears about it when the driver leaves the route.

## How it should work

1. The phone of the driver sends positions while the app is open.
2. Accepted passengers see them at once.
3. Less than 700 m before the pickup, the passenger gets one message.
4. More than 500 m away from the route, for 60 seconds and 3 positions: the passengers get a warning.

## Contract

- **Java:** `LiveTrips`
- **WebSocket:** the driver sends to `/app/trip/{id}/location`, passengers listen to `/topic/trip/{id}/location`
- **Table:** none. The last position is only in memory.
- **Flag:** `route-deviation`
- **Needs:** `trip`, `offer`, `request`, `road`, `feature/push`

## Must stay true

- Only the driver of this trip can send: `LiveLocationIT`
- Only an accepted passenger can listen. A pending one would see the driver leave home: `TopicSubscriptionGuardTest`
- One wrong GPS point is no alarm: `RouteWatchTest`
- A position older than 15 minutes counts as unknown: `LiveTripTest`

## Delete and rewrite when

- there is a second server. Positions in the memory of one server are then the wrong design.

## Don't delete when

- "No position arrives": first check if the phone sends one (permission, app in the background). A web app can't send in the background.
- "No message on the phone": the push keys are missing, see `feature/push`.
- "The warning never comes on my computer": without a Google key the route is a straight line, and the warning is off on purpose.
- "Listening is refused": the rule is in `security/TopicSubscriptionGuard`.

## Known gaps

- The warning was tested with made-up positions, never in a car.
