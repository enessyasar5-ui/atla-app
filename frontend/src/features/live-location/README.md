# live-location

**Purpose.** The live lines between a driver and the passengers: where the car is, and who waits near the road.

## How it should work

1. While driving, the phone of the driver sends its position, at most every four seconds.
2. An accepted passenger gets these positions, and a sign when the driver leaves the planned road.
3. A driver who drives hears about passengers who wait near the road. At most six are kept.
4. When the ride ends, the listening ends.

## Contract

- **Door:** `useOwnPosition`, `useTripPublisher`, `useDriverLocation`, `useNearbyPassengers` in `index.ts`
- **WebSocket:** sends to `/app/trip/{id}/location`, listens to `/topic/trip/{id}/location` and `/topic/driver/{id}/passenger-intents`
- **Needs:** `lib/websocket`, `lib/geo`

## Must stay true

- Nothing is sent without an active trip: `10a`, `17`
- The position goes out also when the map doesn't load: `09c`
- Not more often than every four seconds: `17`
- After the ride nobody listens any more: `07a`, `16`
- After a logout the line is closed. The next person gets their own: `20`
- After a broken connection the listening starts again by itself: `07c`, `14b`
- The same waiting passenger is shown once: `14`

The numbers are scenarios in `e2e/screens`.

## Delete and rewrite when

- the app gets its own code on the phone. A web page can't send a position in the background.
- the live connection changes from STOMP to something else.

## Don't delete when

- "The car doesn't move": first check if the driver allowed the position, and if the app is open on their screen.
- "Listening is refused": the server decides, see `security/TopicSubscriptionGuard`.
- "The wrong-road warning is wrong": the server measures it, see `transport/live`.

## Known gaps

- When the connection breaks, positions sent in between are lost. The next one comes four seconds later.
