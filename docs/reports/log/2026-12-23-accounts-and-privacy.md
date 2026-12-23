# Accounts and privacy

23 December 2026. State: draft.

**Problem.** Users and sign-in were the last older part. The privacy code had a list of what to delete, and nobody updated the list when a new table came.

**What the tests found.** I wrote 13 tests first and ran them with the old code. [Seven failed](https://github.com/enessyasar5-ui/atla-app/actions/runs/51194865562):

- **Homes were in the list of stops.** If a driver starts a route at home, the app saves this place as a stop. Every signed-in user got it with the list of stops.
- **"Delete my account" left data.** The driver licence, the plate, the insurance number, home and work of a driver, waiting places and the start of routes stayed in the database.
- **"Download my data" was not complete.** The same data was missing there.
- **The login limit had a hole.** The limit is 10 wrong passwords. I sent 40 at the same moment, and the app checked all 40.
- **Company codes had the same hole.** The app checked 17 codes, and the limit is 10.
- **A very long password gave a server error**, and a very long address gave a wrong message.

There are no real users yet, so no real person was affected.

**What I did.**

- Three modules: `account` (who you are), `profile` (the page about me) and `privacy`.
- Privacy has no list any more. Every module that keeps personal data says what it knows and how to delete it. The app finds these classes itself.
- One test looks for a deleted person in every text and place column of the database. If a new table keeps personal data and forgets the deletion, this test can fail, as long as the test person uses the new feature.
- A place that somebody chose on the map is visible only to this person. After a deletion it moves to a rough place, about 1 km.
- An attempt counts before the password or the code is checked.

**Proof.**

| Check | Before | After |
|---|---|---|
| Integration tests | 111 passed | 124 passed |
| Unit tests | 92 passed | 96 passed |

[CI run with the new code](https://github.com/enessyasar5-ui/atla-app/actions/runs/51196864014).

**What is still open.**

- A route still shows its exact start to people who look for a ride. If the driver starts at home, they see the home. This needs a product decision.
- E-mails are not verified, and there is no "I forgot my password".
- Complaints about a person stay after the deletion. A lawyer must say how long.
- Registration has no limit for one address.

**Which part of the product does this help?** The pilot asks if people feel safe. Nobody should learn from the app where a colleague lives.
