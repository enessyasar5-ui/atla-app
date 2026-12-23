# company

**Purpose.** A company ride needs no subscription, so a membership is worth money. Only real employees should get in.

## How it should work

1. An admin makes a company and a code. The code has a last day and a number of uses (standard: 14 days, 20 people).
2. The employee types the code in the profile.
3. When a person leaves the company, the company rides stop at once.

## Contract

- **Java:** `Companies`
- **HTTP:** `POST /api/company/join`, `/api/admin/companies`, `/api/admin/company-invites/{id}`
- **Tables:** `companies`, `company_memberships`, `company_invites`
- **Flag:** `company-invite`
- **Errors:** `INVITE_INVALID`, `ALREADY_MEMBER`, `TOO_MANY_ATTEMPTS`, `INVALID_LIMIT`, `INVALID_NAME`
- **Needs:** `account`, `audit`, `notice`
- **Screen:** `frontend/src/features/company-invite`

## Must stay true

- A membership never comes by itself: `AccessControlIT`
- Used, stopped, old and unknown codes give the same answer: `CompanyInviteIT`
- The last use goes to one person, and 10 wrong codes stop the person: `CompanyInviteIT`

## Delete and rewrite when

- companies join in another way, for example with the company e-mail. The owner wants to think about this after the test phase.

## Don't delete when

- "The code doesn't work": look at the last day and the number of uses first.
- "A member can't see a company ride": see `transport/offer`.

## Known gaps

- Other modules read `company_memberships` directly. No test checks who may do this.
