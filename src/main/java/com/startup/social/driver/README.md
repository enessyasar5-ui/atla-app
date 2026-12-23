# driver

**Purpose.** Only a checked driver takes people. Drivers get points as a thank-you, never money.

## How it should work

1. A person applies with licence, plate and car. The state is `PENDING_REVIEW`.
2. An admin says yes or no, and the person gets a message.
3. After a finished ride with boarding, the driver gets points and can use them at a venue.
4. Bad ratings or reports send the driver back to the review.

## Contract

- **Java:** `Drivers`, `DriverPoints`
- **HTTP:** `/api/drivers/me`, `/api/drivers/applications`, `GET /api/admin/driver-applications`
- **Tables:** `driver_profiles`, `vehicle_profiles`, `driver_point_transactions`
- **Errors:** `PLATE_IN_USE`, `DRIVER_PROFILE_REQUIRED`, `DRIVER_NOT_APPROVED`, `NOT_ENOUGH_POINTS`
- **Needs:** `account`, `transport/road`, `event` (venues), `audit`, `notice`

## Must stay true

- Only an admin approves: `AccessControlIT`, `AdminIT`
- Points can't be used twice and don't get lost: `ConcurrencyIT`
- A person who applies again is marked, so the admin sees it: `DecisionIT`
- Points never become money. This keeps the app away from being a taxi. It is a decision, not tested: don't add an address that pays out.

## Delete and rewrite when

- an unchecked driver appears in the search and the reason is here,
- the documents are checked by an outside service.

## Don't delete when

- "The driver got no points": was there a boarding? Drivers of a company collect no points at all.
- "The driver is in review again": see the rule in `feature/rating`.

## Known gaps

- "A company manages me" is not checked.
- Photos of documents are not possible yet. The owner must decide first, because it is sensitive data.
