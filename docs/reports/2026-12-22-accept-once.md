# One waiting passenger, one driver

22 December 2026. State: draft.

**Problem.** A passenger can wait on the map, and a driver who passes can press "accept". I wanted to test what happens when two drivers press at the same moment. The test found something worse: the button never worked. Every try ended with a server error, because the passenger's name was read after the database connection was closed. Behind that was a second mistake: nothing checked if another driver had already taken this passenger.

**What I did.**

- Accepting is one step now. The passenger is locked, the ride is made and approved. If one part fails, nothing is saved and the passenger keeps waiting.
- A passenger who is taken, has cancelled or waited too long can't be accepted.
- Invite points are also given when the driver ends the whole trip. Before, they were given only when the driver finished a single ride.
- The database adds up invite points and no-shows itself, so nothing is lost when two trips end together.

**Proof.** 3 new tests. With the old code [two of them failed](https://github.com/enessyasar5-ui/atla-app/actions/runs/51140885078).

**What is still open.** The button itself has no browser test yet.

**Which part of the product does this help?** This is the spontaneous part of Atla: "I'm going there anyway, get in".
