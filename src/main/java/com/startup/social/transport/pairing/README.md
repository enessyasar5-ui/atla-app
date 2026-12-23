# pairing

**Purpose.** People feel safe when they can say "never again with this person". And the same two people shouldn't ride together all the time, because then they can leave the app.

## How it should work

1. After a common ride request, one side blocks the other. From then on, both don't see each other.
2. More than 3 rides together in 14 days: the driver is last in the list.
3. More than 5: the driver is shown only when no other driver fits.

## Contract

- **Java:** `Pairing`. It asks for past rides with `SharedRides`.
- **HTTP:** `GET /api/blocks`, `POST /api/blocks`, `DELETE /api/blocks/{id}`
- **Table:** `user_blocks`
- **Flags:** `user-block`, `repeat-limit`
- **Settings:** `APP_PAIRING_DAYS`, `APP_PAIRING_OFTEN_AFTER`, `APP_PAIRING_STOP_AFTER`
- **Needs:** `account`

## Must stay true

- A block works in both directions, and the other person is not told: `PairingIT`
- You can only block a person you had a ride request with: `PairingIT`
- Nobody stays without a ride because of the repeat limit: `PairingIT`

## Delete and rewrite when

- a blocked person appears anywhere in the app.

## Don't delete when

- "Two colleagues are separated too early": the numbers are settings. Going and coming back are two rides.
- "The driver is missing in the search": first check the order in `match`.
- "A blocked person can still finish the ride": a block doesn't cancel an approved ride. This is in the contract.

## Known gaps

- Going and coming back count as two.
