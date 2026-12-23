# waiting

**Purpose.** No driver fits now, so the passenger waits. A driver who passes later can take this person.

## How it should work

1. The passenger leaves a wish: from here to there. It ends after 2 hours.
2. Drivers who pass within 2 km in the same direction hear about it. They see only the first name.
3. One driver accepts, and a normal ride starts in `request`.

## Contract

- **Java:** `WaitingPassengers`
- **HTTP:** `POST /api/intents`, `GET /api/intents/me`, `DELETE /api/intents/{id}`. "Accept" is in `request`.
- **WebSocket:** `/topic/driver/{id}/passenger-intents`
- **Table:** `passenger_intents`
- **Errors:** `NOT_WAITING`, `NO_ACTIVE_TRIP`, `ALREADY_ACCEPTED`
- **Needs:** `account`, `road`, `pairing`, `shared`

## Must stay true

- A person has one wish at a time: `DriverIT`
- One driver takes it, also when two press at the same moment: `ConcurrencyIT`
- The distance is measured to the line, not to the corners, and the direction counts: `RouteFitTest`
- Before the yes, the passenger doesn't see where the route passes. It could be the driver's home: `DriverIT`

## Delete and rewrite when

- drivers get wishes that are not on their way.

## Don't delete when

- "The driver accepts and gets an error": the ride is made in `request` and checked in `match`. A good place to stop may be missing.
- "The usual driver hears nothing": another driver fits, see `pairing`.

## Known gaps

- The passenger gets no message when the wish ends.
- It reads the trip table directly.
