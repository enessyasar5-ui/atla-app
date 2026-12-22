# Foundation 1: database, demo data, requests at the same time

22 December 2026. State: draft.

## Problem

Before I split the big service, three things had to be safe:

- **Database.** Hibernate changed the tables by itself at every start. There was no list of changes and no way to test one.
- **Demo data.** The main class had 1,075 lines, and almost all of it was demo data. The demo company was also created in production.
- **Requests at the same time.** Nobody had tested this.

## What I found

I wrote the tests first and ran them with the old code:

| Test | Expected | Old code |
|---|---|---|
| 24 wrong PINs at the same moment | 5 are checked, then it locks | all 24 were checked |
| "Finish this ride", 6 times at the same moment | counts once | counted 6 times |
| 8 people want the last 2 seats | 2 get one | correct |
| 6 people want the last place of an event | 1 gets it | correct |

So the PIN limit didn't work against a program that sends many guesses at once.

## What I did

- **One change at a time for a route.** The app locks the route first and reads the ride after that. This is one place in the code for boarding, no-show, finish and all other changes.
- **Points** are locked while they are counted. New tests check that the same points can't be spent twice, and that no points get lost when many rides finish together.
- **Flyway** manages the tables now. Every change is a numbered SQL file. Hibernate only checks, and the app doesn't start if the tables are wrong.
- **An old database keeps its data.** A test fills an old database, updates it and looks if everything is still there.
- **Demo data** has its own package. The main class has 12 lines now. In production there is no demo company any more.

## Proof

| Check | Before | After |
|---|---|---|
| Integration tests with a real MySQL | 41 passed | 50 passed |
| Unit tests | 80 passed | 79 passed |
| Browser tests | 9 passed | 9 passed |

There is one unit test less: the demo data test used fake tables. A test with the real database replaces it.

Runs: [old code, two tests fail](https://github.com/enessyasar5-ui/atla-app/actions/runs/51124355118), [new code](https://github.com/enessyasar5-ui/atla-app/actions/runs/51125409282).

## If you already have a local database

Make a backup first (`scripts/backup-db.ps1`). Set `APP_JPA_DDL_AUTO=update` for the first start, so missing columns are added. After that, set it to `validate`.

## What is still open

- When a driver approves a ride, the app can ask Google for a new route while the lock is held. Other people on the same route wait during that time.
- The points for inviting a friend and the no-show counter have no lock yet.
- A new value in a fixed list (for example a new ride status) needs its own SQL file.

**Which part of the product does this help?** The PIN is there so that nobody gets into the wrong car. It must also hold when somebody tries to cheat.
