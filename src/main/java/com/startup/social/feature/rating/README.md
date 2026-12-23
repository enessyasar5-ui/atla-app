# rating

**Purpose.** After the ride both sides say how it was. Bad drivers stop before something happens.

## How it should work

1. A ride that happened can be rated for 7 days, once by each side, with 1 to 5 stars and fixed tags.
2. A report has a category and goes to an admin.
3. A driver with an average below 3.5 (at least 5 ratings), or with 3 open reports, waits for a review and is not shown any more.

## Contract

- **Java:** `Ratings`
- **HTTP:** `POST /api/ratings`, `GET /api/ratings/pending`, `GET /api/ratings/users/{id}`, `POST /api/reports`, `/api/admin/reports`
- **Tables:** `trip_ratings`, `user_reports`
- **Flag:** `trip-rating`
- **Errors:** `NOT_RATEABLE`, `ALREADY_RATED`, `INVALID_RATING`, `INVALID_REPORT`
- **Needs:** `account`, `transport/request` (read only, with RideLookup), `driver`, `audit`, `notice`
- **Screen:** `frontend/src/features/trip-rating`

## Must stay true

- Only people of this ride can rate or report: `AccessControlIT`
- Once for each side, and only after the ride happened: `RideFeaturesIT`
- The reported person is never told: `DecisionIT`

## Delete and rewrite when

- people can rate rides that didn't happen.

## Don't delete when

- "An approved driver is in review again after one new rating": this is the contract. Old ratings still count, and the owner decided to keep it (23 December 2026).
- "The driver is not in the search": the state is in `driver`.

## Known gaps

- There is no test for the average of 3.5. Only the three reports are tested.
