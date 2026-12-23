# commute

**Purpose.** Home and work: the two places a person saves once and uses every day.

## How it should work

1. Both places are in the profile. Passenger and driver use the same two.
2. A saved place has two points: the one the person chose, and the nearest one on a road. The server finds the second.
3. Rides use the point on the road. The place picker shows the chosen point.

## Contract

- **Door:** `passengerCommuteLocation`, `commutePickerLocation`, `commutePayload` in `index.ts`
- **HTTP:** `PATCH /api/me/commute-locations`, sent by the ride screens
- **Needs:** `lib/geo`, `lib/i18n`

## Must stay true

- The picker shows the chosen point. When it showed the point on the road, the home moved a little with every save: `commute.test.ts`, `18a`
- Saving one place doesn't touch the other: `commute.test.ts`
- A place that isn't saved is null, not zero: `commute.test.ts`

## Delete and rewrite when

- people need more than two places.

## Don't delete when

- "My home is on the wrong side of the street": the point on the road comes from the server, see the `profile` module.
- "Work is empty": look at `/api/me` first.

## Known gaps

- None known.
