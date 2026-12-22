# Architecture and code quality

This page is about the code of Atla: how it's built, why, and what is still weak. The [README](README.md) explains how to run it.

Atla is a ride sharing and events app. The backend is Java 21 and Spring Boot 4.1 with MySQL. The frontend is React and TypeScript.

## How it's built

```
React app --HTTP / WebSocket--> controller --> service --> repository --> MySQL
                                                  |
                                                  +--> interfaces for outside services
                                                       (routes, SMS, refunds, webhooks)
```

- **Controllers** handle HTTP. The business rules are in the **services**.
- **DTOs** keep the database entities separate from the API.
- Newer features have their own package under `feature/` (safety, rating, push, privacy, referral, hazard), so one feature is in one place.

## Object-oriented design, with examples

| Idea | Where | Why |
|---|---|---|
| Interface instead of a fixed provider | [`RefundGateway`](src/main/java/com/startup/social/payment/RefundGateway.java), [`SmsSender`](src/main/java/com/startup/social/feature/safety/SmsSender.java) | There's no real provider yet, the default is a stand-in. When I add one as a new class, Spring uses that one and the services don't change. |
| Interface with a real class behind it | [`RouteGeometryService`](src/main/java/com/startup/social/service/RouteGeometryService.java) | The real one calls Google. The tests replace it with a fake, so they need no network. |
| Inheritance | [`ApiException`](src/main/java/com/startup/social/exception/ApiException.java) and its 5 subclasses | Each error type knows its own HTTP status. One handler turns all of them into the same JSON. |
| One class, one job | [`RoadClassifier`](src/main/java/com/startup/social/service/RoadClassifier.java), [`StopPointSelector`](src/main/java/com/startup/social/service/StopPointSelector.java) | The first decides what kind of road it is, the second picks the stop. Both can be tested without a database. |
| Small objects that can't change | [`NoStopRange`](src/main/java/com/startup/social/service/NoStopRange.java) (a Java record) | It holds a part of the route and also answers the question "can a car stop here?". |

## One problem: where can a car stop?

The app must not tell a passenger to wait on a motorway. Google gives the steps of a route, but not the type of the road. So `RoadClassifier` reads the step text and decides.

These are the rules I chose:

1. Motorways, ramps, bridges and tunnels are never allowed.
2. A bus stop is the best place, then a main street, then a side street.
3. If in doubt, say no. A wrong "no" means a longer walk. A wrong "yes" is dangerous.

Rule 3 isn't finished. If an old route has no step data, only bus stops are allowed. But a step without a road name still counts as a side street, and I want to close that gap.

The tests use 25 saved İzmir routes, so they run without calling Google.

## Safety in the code

- **Two people, one last seat:** the event or route row is locked in the database while the seat count is checked, so two requests can't both take the last seat.
- **Boarding PIN:** it locks after 5 wrong tries, and the driver's app never receives the PIN.
- **Google costs:** `GoogleApiBudget` stops calling Google at a daily limit. Routes and walking distances then use a simpler estimate, and place search returns nothing.
- **Payment messages:** a message counts once, and only with the right signature and amount. The payment row is locked while this happens.
- **Default secret:** the app doesn't start with the old JWT key that was public.

## Tests

From the CI runs of 22 December 2026:

| Check | Result |
|---|---|
| Unit tests | 80 passed |
| Integration and security tests, with a real MySQL | 41 passed |
| Browser tests (Playwright) | 9 passed |
| Frontend: types and build | passed |
| Backend container: builds, starts, is not root | passed |
| Security scans (secrets, packages, code) | passed |

How it got there: [security report](docs/reports/2026-12-22-security.md).

The integration tests act like an attacker. For example, they send a token signed with the wrong key, or try to cancel another person's ride. More in [docs/testing.md](docs/testing.md) (Turkish).

## What is still weak

- `TransportService` has about 2,400 lines and does too many jobs. I want to split it into route offers, ride requests and trips.
- `SocialApplication` also creates the demo data. That should be its own class.
- Payments, refunds and SMS are not real yet. The stand-ins say so: a refund is shown as waiting.
- Nobody can join a company from the app yet. New users start without one.
- `RoadClassifier` is all static methods, so it can't be swapped like the interfaces above.
- The database changes with `ddl-auto=update`. There's no migration tool yet.
- The login limit and the Google limit are kept in memory, so they only work with one server.

## Who did what

I'm the main developer. [onurtamer](https://github.com/onurtamer) wrote important parts of the backend hardening: the error classes, the webhook check, the row locks, the WebSocket permissions and the client IP check.

I also worked with an AI assistant (Claude Code) on the code and on this page. Some commits say so, but not all of them.
