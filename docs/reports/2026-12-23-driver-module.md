# Drivers and waiting passengers as modules

23 December 2026. State: draft.

**Problem.** Seven parts of the app read the driver table directly. The code for waiting passengers was in one class of 373 lines, and nobody had tested most of it.

**What the tests found.** I wrote 8 tests from the outside first and ran them with the old code. [One failed](https://github.com/enessyasar5-ui/atla-app/actions/runs/51169828845), and behind it were three mistakes:

- **Drivers missed passengers.** The app measured the distance to the corner points of the route and not to the line. On a long straight road, a passenger could stand next to the road and the driver heard nothing.
- **The wrong direction.** A passenger who wanted to go the other way was offered to the driver too.
- **Two wishes at once.** If a passenger made a new wish, an older one could stay open and another driver could take it.

**What I did.**

- `driver` has two interfaces now, `Drivers` and `DriverPoints`. It is the only part that reads the driver tables.
- `waiting` is the ninth part of `transport`. I didn't fix the old class. I deleted it and wrote it again from the tests, as I decided for all modules.
- Before a driver accepts, drivers see only the first name of a waiting passenger. The full name was sent to every driver near the route.

**Proof.**

| Check | Before | After |
|---|---|---|
| Integration tests | 103 passed | 111 passed |
| Unit tests | 87 passed | 92 passed |

[CI run with the new code](https://github.com/enessyasar5-ui/atla-app/actions/runs/51171710931).

**What is still open.**

- Users and sign-in are the last older part.
- A driver can say "a company manages me" without a check.
- A passenger whose wish ends after 2 hours gets no message.

**Which part of the product does this help?** The driver goes there anyway. Now the app also sees the passenger who stands on that way.
