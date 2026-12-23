# privacy

**Purpose.** The law (KVKK) and respect: a person can see the own data, and can leave.

## How it should work

1. Nobody registers without the terms. A new version of the text asks everybody again.
2. "Download my data" asks every module what it knows.
3. "Delete my account" waits 30 days. Until then the person can stop it. Then every module deletes its part.

## Contract

- **Java:** `Privacy`. It finds the data with `PersonalData`.
- **HTTP:** `/api/privacy` and below
- **Table:** none. The dates are in `users`.
- **Error:** `TERMS_REQUIRED`
- **Needs:** `account`, `feature/safety` (old links)
- **Screen:** `frontend/src/features/privacy`

## Must stay true

- After the deletion, the person is in no table, also not in new ones: `AccountIT`
- One person who can't be deleted doesn't stop the others, and nobody is deleted by half: `PrivacyServiceTest`

## Delete and rewrite when

- the law or the lawyer asks for another process.

## Don't delete when

- "Something is left after the deletion": the module that owns this table has a wrong or missing `PersonalData` class. Fix it there.
- "The text is wrong": it is in `frontend/public/legal`. Change `LEGAL_VERSION` too.

## Known gaps

- The legal text is a draft. A lawyer must read it.
- Reports stay after a deletion.
