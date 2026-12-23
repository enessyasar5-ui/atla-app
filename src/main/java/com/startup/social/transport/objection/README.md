# objection

**Purpose.** The road rules make mistakes. A passenger can say "this place is fine", and an admin decides.

## How it should work

1. The passenger chose a forbidden place and presses "Do you think this is a mistake?".
2. The admin says yes or no, and the passenger gets a message.
3. After a yes, 30 m around the place is open, but only for people who choose it themselves.
4. An objection is `OPEN`, then `APPROVED` or `REJECTED`. The admin can change the answer later: `REJECTED` closes the place again. Every answer is written to `audit` and sent with `notice`.
5. The admin sees only open objections, the oldest first.

## Contract

- **Java:** `StopObjections`. Only `match` uses it.
- **HTTP:** `POST /api/stop-objections`, `/api/admin/stop-objections`
- **Table:** `stop_objections`
- **Fields:** `reason` is a word of `OwnStop.Reason` or empty, at most 20 letters. `note` is cut at 300. The download of my data calls them `stopObjections`
- **Flag:** `own-stop`. When it is off, nobody can send an objection. Admins still see the old ones
- **Errors:** `TOO_MANY_OBJECTIONS`, `INVALID_STATUS`
- **Needs:** `account`, `road`, `shared`, `audit`, `notice`

## Must stay true

- An objection opens nothing by itself: `OwnStopIT`
- 5 objections per person in 24 hours, also when the answers came: `OwnStopIT`
- Only 30 m open, not the whole street: `OwnStopIT`
- Delete my account: open and refused objections go. An approved place stays for the others, without the words of the person: `AccountIT`

## Delete and rewrite when

- a place opens without an admin.

## Don't delete when

- "The app itself doesn't use the open place": correct. It is only for passengers who choose it.
- "Many objections for the same road": the rule in `transport/road` is wrong. Fix it there.

## Known gaps

- An open place stays open forever, also when the road changes.
