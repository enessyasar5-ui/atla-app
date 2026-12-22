# The transport code in five modules

22 December 2026. State: draft.

## Problem

`TransportService` had 2,403 lines. Stops, routes, trips, matching and ride requests were in one class. I couldn't change one of them without reading all of them, and I couldn't delete one of them at all.

## What I did

1. **First the tests.** 14 new tests use the app only from the outside: publish a route, search, ask, approve, get in, finish. They passed with the old code.
2. **Then the split.** The class became five modules: `stop`, `offer`, `trip`, `match`, `request`. Each has one interface, and nobody outside can see the classes behind it.
3. **Then the guard.** A test checks the borders: which module may use which, and who owns which table. I broke the rules on purpose, and the test found all three mistakes.

## Can a module really be deleted?

I tried it with the class that decides if a car can stop on a road. I deleted it and wrote it again from the interface and the tests. Then I compared both versions on 25 saved İzmir routes:

| 481 parts of the routes | |
|---|---|
| Same answer | 424 |
| Stricter, on purpose | 57 |
| Less strict | 0 |

The 57 are roads without a known type, for example only "turn right". They are 21 of 457 km. The old code said "a car can stop here", but my rule is: if in doubt, don't stop. Now the app chooses only bus stops there. (Later the same day: a passenger can choose such a place, see [this report](2026-12-22-invites-and-own-stop.md).) One of them was the exit of a fast road.

## Proof

| Check | Before | After |
|---|---|---|
| Biggest transport class | 2,403 lines | 552 lines |
| Unit tests | 79 passed | 85 passed |
| Integration tests with a real MySQL | 50 passed | 64 passed |
| Browser tests | 9 passed | 9 passed |

The 14 outside tests are the same before and after: [old code](https://github.com/enessyasar5-ui/atla-app/actions/runs/51128094934), [new code](https://github.com/enessyasar5-ui/atla-app/actions/runs/51131936270). The 16 older unit tests kept their content too, only the way they build the service changed.

## What went wrong on the way

- One of my new tests found an old bug in the demo data: if somebody had shared the demo ride, the app didn't start a second time. Now the old demo ride is ended and not deleted.
- The rewrite of the road rules has 220 lines and the old one had 243. So a rewrite doesn't make the code much shorter. The gain is that it has an interface now.

## What is still open

- `RideRequestService` still has 552 lines. That is a lot for one class.
- Seven older classes read the ride and trip tables directly. The list may only get shorter.
- Payments, events and companies are not modules yet.
- When a whole trip ends, invite points are not given. This was so before, too.
- Two drivers could accept the same waiting passenger at the same moment. This has no test yet.

**Which part of the product does this help?** Finding a safe place to get in is the heart of Atla. Now I can change it alone.
