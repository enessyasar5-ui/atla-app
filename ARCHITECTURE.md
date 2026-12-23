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
- The **transport** code is split into [modules](src/main/java/com/startup/social/transport/README.md). Each has one interface, and a test checks the borders.
- Everything else is split the same way. [The map](docs/features/README.md) lists all 26 modules, and each one has a page: how it should work, its contract, and when to delete it.

## Object-oriented design, with examples

| Idea | Where | Why |
|---|---|---|
| Interface instead of a fixed provider | [`RefundGateway`](src/main/java/com/startup/social/payment/RefundGateway.java), [`SmsSender`](src/main/java/com/startup/social/feature/safety/SmsSender.java) | There's no real provider yet, the default is a stand-in. When I add one as a new class, Spring uses that one and the services don't change. |
| Interface with a real class behind it | [`RouteGeometryService`](src/main/java/com/startup/social/transport/road/RouteGeometryService.java) | The real one calls Google. The tests replace it with a fake, so they need no network. |
| Inheritance | [`ApiException`](src/main/java/com/startup/social/exception/ApiException.java) and its 5 subclasses | Each error type knows its own HTTP status. One handler turns all of them into the same JSON. |
| One class, one job | [`RoadRules`](src/main/java/com/startup/social/transport/road/RoadRules.java), [`StopPointSelector`](src/main/java/com/startup/social/transport/road/StopPointSelector.java) | The first decides what kind of road it is, the second picks the stop. Both can be tested without a database. |
| Small objects that can't change | [`NoStopRange`](src/main/java/com/startup/social/transport/road/NoStopRange.java) (a Java record) | It holds a part of the route and also answers the question "can a car stop here?". |

## One problem: where can a car stop?

The app must not tell a passenger to wait on a motorway. Google gives the steps of a route, but not the type of the road. So `RoadRules` reads the step text and decides.

These are the rules I chose:

1. Motorways, ramps, bridges and tunnels are never allowed.
2. A bus stop is the best place, then a main street, then a side street.
3. If in doubt, say no. A wrong "no" means a longer walk. A wrong "yes" is dangerous.

If the step has no road name ("turn right"), the app chooses only bus stops there. Passengers can choose such a place themselves, after a warning. If an old route has no step data, only bus stops are allowed.

The tests use 25 saved İzmir routes, so they run without calling Google.

## Safety in the code

- **Two people, one last seat:** the event or route row is locked in the database while the seat count is checked, so two requests can't both take the last seat.
- **Boarding PIN:** it locks after 5 wrong tries, also when they come at the same moment, and the driver's app never receives the PIN.
- **Google costs:** `GoogleApiBudget` stops calling Google at a daily limit. Routes and walking distances then use a simpler estimate, and place search returns nothing.
- **Payment messages:** a message counts once, and only with the right signature and amount. The payment row is locked while this happens.
- **Default secret:** the app doesn't start with the old JWT key that was public.

## Tests

From the CI runs of 24 December 2026:

| Check | Result |
|---|---|
| Unit tests of the server | 165 passed |
| Unit tests of the screens | 81 passed |
| Integration and security tests, with a real MySQL | 148 passed |
| Scenarios of the screens, with a fake server and a fake map | 55 passed |
| Browser tests (Playwright) | 15 passed |
| Frontend: types and build | passed |
| Backend container: builds, starts, is not root | passed |
| Security scans (secrets, packages, code) | passed |

The tests are tested too. Once a week CI breaks 59 rules on purpose, one at a time, and a test must turn red each time.

How it got there: [reports](docs/reports/README.md). Why it is built like this: [decisions](docs/decisions/README.md).

The integration tests act like an attacker. For example, they send a token signed with the wrong key, or try to cancel another person's ride. More in [docs/testing.md](docs/testing.md) (Turkish).

## What is still weak

- The ride screen is split like the server (`frontend/src/features`). The event and profile pages are not split yet.
- Nobody can pay in the app yet, so every place at a paid event is free again after 30 minutes.
- Three older classes still read a table of another module.
- Payments, refunds and SMS are not real yet. The stand-ins say so: a refund is shown as waiting.
- The login limit and the Google limit are kept in memory, so they only work with one server.

## Who did what

I'm the main developer. [onurtamer](https://github.com/onurtamer) wrote important parts of the backend hardening: the error classes, the webhook check, the row locks, the WebSocket permissions and the client IP check.

I also worked with an AI assistant (Claude Code) on the code and on this page. Some commits say so, but not all of them.
