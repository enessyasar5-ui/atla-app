# profile

**Purpose.** One view about me: name, company, driver state, subscription, home and work.

## How it should work

1. The app asks once at the start and gets everything for the first screen.
2. The person can change to company mode, and save home and work.

## Contract

- **Java:** `Profiles`
- **HTTP:** `GET /api/me`, `PATCH /api/me/context`, `PATCH /api/me/commute-locations`
- **Table:** none. It changes `users` with `Accounts.lock`.
- **Error:** `COMPANY_MEMBERSHIP_REQUIRED`
- **Needs:** `account`, `company`, `subscription`, `transport/road`

## Must stay true

- The password never leaves the server: `AuthenticationSecurityIT`
- Company mode needs a company: `AccountIT`
- The request can't change rights or points: `AccessControlIT`

## Delete and rewrite when

- the first screen needs very different data. There are no rules inside, so this is cheap.

## Don't delete when

- "A value in the profile is wrong": this module only shows it. Go to the module that owns the value.

## Known gaps

- A driver has a second home and work in the driver table.
