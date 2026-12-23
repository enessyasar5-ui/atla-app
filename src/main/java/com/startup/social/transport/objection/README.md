# objection

**Purpose.** The road rules make mistakes. A passenger can say "this place is fine", and an admin decides.

## How it should work

1. The passenger chose a forbidden place and presses "Do you think this is a mistake?".
2. The admin says yes or no, and the passenger gets a message.
3. After a yes, 30 m around the place is open, but only for people who choose it themselves.

## Contract

- **Java:** `StopObjections`. Only `match` uses it.
- **HTTP:** `POST /api/stop-objections`, `/api/admin/stop-objections`
- **Table:** `stop_objections`
- **Flag:** `own-stop`
- **Errors:** `TOO_MANY_OBJECTIONS`, `INVALID_STATUS`
- **Needs:** `account`, `road`, `shared`, `audit`, `notice`

## Must stay true

- An objection opens nothing by itself: `OwnStopIT`
- 5 objections per person and day: `OwnStopIT`

## Delete and rewrite when

- a place opens without an admin.

## Don't delete when

- "The app itself doesn't use the open place": correct. It is only for passengers who choose it.
- "Many objections for the same road": the rule in `transport/road` is wrong. Fix it there.

## Known gaps

- An open place stays open forever, also when the road changes.
