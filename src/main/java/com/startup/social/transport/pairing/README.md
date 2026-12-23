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
- **Flags:** `user-block`, `repeat-limit`. **When `user-block` is off, saved blocks don't count until it is on again** (not tested)
- **Settings:** `APP_PAIRING_DAYS` (14), `APP_PAIRING_OFTEN_AFTER` (3), `APP_PAIRING_STOP_AFTER` (5). The limit starts with one ride more
- **Answers:** 404 for a ride or a block of somebody else. Blocking twice gives the same block. `Pairing.withDrivers` has an answer for every driver it was asked about
- **Needs:** `account`

## Must stay true

- A block works in both directions, and the other person is not told: `PairingIT`
- You can only block a person you had a ride request with: `PairingIT`
- Nobody stays without a ride because of the repeat limit: `PairingIT`. This module only says `TOO_OFTEN`, and `match`, `request` and `waiting` decide what follows
- Delete my account: blocks go in both directions. The download (`blockedPeople`) has only the dates, because the name belongs to the other person: `AccountIT`

## Delete and rewrite when

- a blocked person appears anywhere in the app.

## Don't delete when

- "Two colleagues are separated too early": the numbers are settings. Going and coming back are two rides.
- "The driver is missing in the search": first check the order in `match`.
- "A blocked person can still finish the ride": a block doesn't cancel an approved ride. This is in the contract.

## Known gaps

- Going and coming back count as two.
