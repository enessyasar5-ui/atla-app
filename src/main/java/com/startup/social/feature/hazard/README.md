# hazard

**Purpose.** Drivers know places where a car can't stop, and the map doesn't.

## How it should work

1. An approved driver reports the place where the car is now.
2. When 3 different drivers report within 30 m, or an admin says yes, the place is closed: 40 m of the route in both directions.
3. An admin can say no, and the place is open again.

## Contract

- **Java:** `StopHazards`. `match` asks it for closed parts of a route.
- **HTTP:** `POST /api/stop-hazards`, `/api/admin/stop-hazards`
- **Table:** `stop_hazard_reports`
- **Flag:** `stop-hazards`
- **Errors:** `INVALID_LOCATION`, `INVALID_STATUS`
- **Needs:** `account`, `transport/road`, `driver`, `audit`, `notice`
- **Screen:** `frontend/src/features/stop-hazards`

## Must stay true

- One driver who reports many times counts as one: `RideFeaturesIT`
- One yes of an admin is enough, and one no opens the place: `RideFeaturesIT`

## Delete and rewrite when

- a closed place is still offered.

## Don't delete when

- "The whole road is bad": that is a rule in `transport/road`.
- "The place is closed and I don't know why": look at the reports in the admin page.
- "The place is closed, but one passenger could still choose it": an admin accepted an objection for this place, see `transport/objection`.

## Known gaps

- Reports never get old. A building site stays closed until an admin opens it.
