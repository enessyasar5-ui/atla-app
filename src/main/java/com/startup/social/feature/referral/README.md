# referral

**Purpose.** People bring people. The reward is for a real ride, not for a new account.

## How it should work

1. Everybody has a code of 8 letters and a link.
2. A new person registers with it. A wrong code doesn't stop the registration.
3. After the first ride with boarding, both get 50 points, once.

## Contract

- **Java:** `Referrals`. It also plugs into `SignUpStep`.
- **HTTP:** `GET /api/referrals/me`, and the field `inviteCode` at the registration
- **Table:** none of its own. The columns are in `users`.
- **Flag:** `referral`
- **Needs:** `account`
- **Screen:** `frontend/src/features/referral`

## Must stay true

- The reward comes once, also when many rides end at the same moment: `ConcurrencyIT`
- A wrong code doesn't stop anybody: `AccountIT`

## Delete and rewrite when

- people get points without a ride.

## Don't delete when

- "The points didn't come": was there a boarding with the PIN? See `transport/request`.
- "The number of points is wrong for the business": change the number and its test.

## Known gaps

- It writes into the user table directly.
