# AGENTS.md

Everything an AI assistant needs before it changes this repository. Claude Code, Copilot and others read this one file.

Atla! connects people in İzmir who drive to work with people who go the same way. It isn't a taxi: the driver makes the trip anyway. **Safety comes before speed, and speed before features.** The package is still called `social`.

## Where to look

| You want to | Read |
|---|---|
| change or repair a feature | [docs/features/README.md](docs/features/README.md): it finds the module, and it asks first if the code or the contract is wrong |
| change a file in a module | the `README.md` in the folder of that file. Always, before the first edit |
| know how it is built, and what is weak | [ARCHITECTURE.md](ARCHITECTURE.md) |
| change a screen | [docs/design-tokens.md](docs/design-tokens.md), [e2e/screens/README.md](e2e/screens/README.md) |
| change where a car may stop | [docs/transport-stop-rules.md](docs/transport-stop-rules.md) |
| run or write tests | [docs/testing.md](docs/testing.md) |
| know what comes next | [docs/roadmap.md](docs/roadmap.md) |

`docs/archive` is old. Don't work from it.

## How we work

1. A module that doesn't work is deleted and written again from its page and its tests. It isn't patched ([decision 002](docs/decisions/002-delete-and-rewrite.md)). First read "Don't delete when" on its page: often a setting, another module or the contract is the reason.
2. First the test that is red, then the code. A test that was never red proves nothing.
3. Don't skip, loosen or delete a test to make it green. Don't add a comment that turns a lint rule off. Don't add names to the exception lists in `ModuleBoundaryTest` and `architecture.test.ts`.
4. When you only move code, nothing may change: `node screens/compare.mjs origin/main` (in `e2e/`) must say `0 different`.
5. If your change makes a page wrong, change the page too. Tests compare the pages with the code.
6. Small steps, one thing at a time, on a branch. `main` moves only when CI is green. No force push.

## What must stay true

Every module page has its own rules. These are for everybody:

1. **Rights.** Every address that touches a ride, reservation, link, rating or report checks that the caller takes part in it. A new address needs a line in `AuthenticationSecurityIT` (401 without a login), and `AccessControlIT` if it belongs to somebody.
2. **The home of a driver** is shown as an area until the driver accepts. Every answer to a passenger uses `RouteOffers.viewForOthers`.
3. **The boarding PIN** goes only to the passenger, never to the driver.
4. **Stops** come from `StopPointSelector` and `RoadRules`. Never take the nearest point of a route yourself.
5. **Locks.** Lock the route first, then the ride. Lock the payment first, then the reservation.
6. **Company membership** never comes by itself, because company rides are free.
7. **Personal data.** A new table with it needs a `PersonalData` class, so that "delete my account" stays true.
8. **Outside services are optional.** Without Google, push, SMS and payment the app still works. A stand-in never says that something happened when it didn't.
9. **Tables** change only with a new Flyway file. Never edit one that is on `main`.
10. **The API** is `docs/openapi.json`. First add the new field, much later remove the old one: phones keep old versions.
11. **Secrets** are never in files. There is no default for `APP_JWT_SECRET`. The demo accounts (password `123456`) exist only when a setting turns them on.

## Errors

Every error of the server has the same form: `status`, `code`, `message`, `fieldErrors`, `traceId`.

- Throw `BadRequestException`, `UnauthorizedException`, `ForbiddenException`, `NotFoundException` or `ConflictException`, with a code when a screen has to know the reason: `new ConflictException("EVENT_FULL", "...")`.
- Any other exception counts as a bug: the answer is 500 with a `traceId` and nothing else. Look for that number in the log.
- Read words from the client with `EnumParam.parse`, so an unknown word is a 400.
- Screens look at `code`, never at `message` (`apiError()` in `frontend/src/lib/api.ts`).

## Screens

- Java 21 and MySQL on the server, React 18 and TypeScript in `frontend/`. JSON is Jackson 3 (`tools.jackson`).
- Colours come from the tokens (`var(--ana)`), map colours from `lib/brand.ts`. No other hex values.
- Every text is `t('Türkçe metin')` with Turkish letters, and has an English line in `lib/translations`.
- A feature is used through its `index.ts`. Only `features/map` knows Google Maps.

## Commands

Windows PowerShell. In CI and on Linux it is `mvn` in place of the script.

```powershell
.\scripts\maven.ps1 test                              # server, no database needed
cd frontend; npx tsc -b --force; npm test; npm run lint
cd e2e; npx playwright test -c screens                # screens with a fake server, one minute
.\scripts\run-backend.ps1                             # needs .env and MySQL
```

The integration and browser tests need a database. CI runs them on every pull request (`.github/workflows/ci.yml`). `security.yml` looks for secrets and weak packages, `mutation.yml` tests the tests once a week.

## Good to know

- Many files have Windows line ends. A script that replaces text must handle `\r\n`.
- The answer "yes" to a request is `PATCH /api/routes/requests/{id}/status?status=APPROVED`, in the address and not in the body.
- The demo passenger with an accepted ride is `yolcu.bayrakli@...`, with the driver `driver800@...`.
- New legal texts (`frontend/public/legal`) need a new `LEGAL_VERSION` in `PrivacyService`. Then the app asks everybody again.
- Google calls go through `GoogleApiBudget`, which stops at a daily limit.
