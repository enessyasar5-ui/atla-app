# Claude handoff — read this before changing code (December 2026)

Audience: an AI coding assistant working on this repo. Human-facing summary: `docs/ekip-notu-2026-12.md`.
Product name is **Atla!** (repo/package still called `social`). Backend: Spring Boot 4.1 (JSON: Jackson 3, `tools.jackson.*`) / Java 21 / MySQL. Frontend: Vite + React 18 + Tailwind v4 (`frontend/`). UI language: Turkish first (i18n via `useT()`).

## Branch state
- `main`: merged `onurtamer` + Atla! rebrand + safe pickup rules + optional features (flags) + JWT/demo-seed hardening + test/CI infrastructure.
- `ek-ozellikler/sohbet-engelleme` (local only, not pushed): **parked** features (in-app chat with leak filter, user blocking, repeat-pair limit). Blocking and the repeat limit were written again in `transport/pairing`; only the chat is still parked. Do NOT merge the branch.

## Non-negotiable invariants (tests enforce most of them)
1. **JWT secret**: `APP_JWT_SECRET` is required. The old default `change-me-please-…` is refused in every environment (`JwtUtil`). Never add a fallback secret.
2. **Demo seed**: accounts with password `123456` exist only when `APP_SEED_DEMO_DATA_ENABLED=true`. Keep it false in production configs.
3. **Authorization**: every endpoint touching a ride request, reservation, share link, rating or report checks that the caller is a participant or owner. New endpoints need a line in `src/test/java/com/startup/social/it/AuthenticationSecurityIT` (401 without login) and, if object-scoped, `AccessControlIT` (outsider gets 403/404).
4. **Boarding PIN** is only ever returned to the passenger (`RideRequestService.toRideRequestResponse(request, viewer)`). Never put it in a driver-facing DTO.
5. **Pickup/drop-off selection** goes through `StopPointSelector` + `RoadRules`. Never project onto the raw route without `NoStopRange`s. Rule changes need a case in `RoadRulesIzmirTest` and must keep `RoadRulesFieldTest` green.
6. **Secrets**: never commit `.env`, `*.log`, keys or the ESHOT-derived data changes without the license header. `.gitleaks.toml` allowlists only test values.
7. **External services are optional**: Google (Routes/Roads/Places), Web Push, SMS, refunds degrade gracefully when unconfigured. Keep that property (tests run with them off). A stand-in must never report success for something that did not happen (`RefundGateway` returns false). Google calls go through `GoogleApiBudget`.
8. **Company membership is never automatic**: company rides need no subscription, so a free membership means free rides (`AccessControlIT`).
9. **Payment webhooks** are applied once, under a row lock, and only when the amount matches (`PaymentWebhookIT`). Lock order: payment first, then reservation.
10. **Route changes take turns**: every change of a ride starts with `RouteOffers.lock` (route row first, then the ride). Never lock a ride before its route (`ConcurrencyIT`).
11. **Schema**: only through a new Flyway file; never edit one that is on `main`.
12. **API**: `docs/openapi.json` is the contract (`ApiContractIT`). Add a new field first and remove the old one later: phones keep old versions.
13. **Personal data**: a module that keeps it implements `account/PersonalData`; `AccountIT` looks for a deleted person in every table.
14. **Places people choose are private**: a temporary stop is visible only to its creator. A driver's home is shown as an area until the driver accepts: every answer to a passenger uses `RouteOffers.viewForOthers`, and live position and share links need an `APPROVED` ride (`DriverHomeIT`).

## Where things live
- Feature flags: `config/FeatureFlags.java` (`app.features.<name>=false` disables; unlisted = on), `GET /api/features`, frontend `lib/features.ts` → `useFeature('<name>')`. Map of all features: `docs/features/README.md`.
- Every module has a `README.md` next to its code with the same parts (purpose, how it should work, contract, what must stay true, when to delete, when not). `ModulePagesTest` fails if a page names something that doesn't exist. Frontend parts of optional features: `frontend/src/features/<name>/`.
- Transport is split into modules: read `src/main/java/com/startup/social/transport/README.md` first. Use a module only through its interface; `ModuleBoundaryTest` fails otherwise. Do not extend its list of older readers.
- Stop rules: `transport/road/RoadRules`, `StopPointSelector`, `BusStopIndex` (ESHOT CSV `src/main/resources/data/eshot-duraklar.csv`, refresh with `scripts/update-eshot-stops.py`), `WalkingDistanceService`. Docs: `docs/transport-stop-rules.md`.
- Security config: `security/SecurityConfig.java` (`/api/admin/**` = ROLE_ADMIN; public: `/api/auth/**`, `GET /api/features`, `POST /api/client-errors`, `GET /api/public/trip-share/*`).
- Design: `docs/design-tokens.md`. Use `var(--ana)`, `--ana-yazi`, `--ana-metin`, `--vurgu` …; never hardcode hex in components (map markers use `lib/brand.ts`). Old tokens `--kiremit`/`--adacayi` are gone.
- i18n: wrap UI strings in `t('Türkçe metin')` and add the English line to the matching `frontend/src/lib/translations/*.ts`; keys must be unique per file.

## Commands
- Backend unit tests: `.\scripts\maven.ps1 test` (Windows wrapper) / `mvn -B test` (CI, Linux).
- Integration + security tests: `.\scripts\test-integration.ps1` → `mvn verify -Pintegration` against `social_db_it` (emptied and migrated each run; config `src/test/resources/it.properties`).
- E2E: `.\scripts\test-e2e.ps1` (Playwright in `e2e/`, starts its own backend :8091 on `social_db_e2e` and frontend :5174).
- Frontend: verify with `npx tsc -b --force` and `npx vite build`; both must pass (CI checks both).
- Run locally: backend `.\scripts\run-backend.ps1` (needs `APP_DB_PASSWORD`; reads root `.env` via `spring.config.import`), frontend `npm run dev` in `frontend/`.

## CI (GitHub Actions)
- `.github/workflows/ci.yml`: unit, integration (MySQL service), frontend build, e2e.
- `.github/workflows/security.yml`: gitleaks (full history), OSV-Scanner (pom.xml + lockfiles), Semgrep (fails on ERROR severity), npm audit (high+).
- Dependabot: `.github/dependabot.yml`.
- If a job is red, read its log and artifacts (surefire/failsafe reports, Playwright report) before changing code. Do not weaken a security test to make it pass; fix the code or ask the owner.

## Gotchas
- Several frontend files use CRLF line endings (`types/api.ts`, `auth-page.tsx`, translations…). Scripted find/replace must handle `\r\n`.
- `RideRequest` status changes: `PATCH /api/routes/requests/{id}/status?status=…` (query param, not body).
- The demo passenger with a seeded APPROVED ride is `yolcu.bayrakli@…` on `driver800@…`'s route (used by `AccessControlIT` and e2e).
- Legal texts in `frontend/public/legal/*.md` are drafts pending a lawyer; bump `LEGAL_VERSION` in `privacy/PrivacyService` when they change (users are asked to re-accept).

## Open items (owner decides)
Lawyer review (`docs/legal/avukata-sorular.md`), Google key rotation/restriction (`docs/google-api-guvenlik.md`), real payment/refund (iyzico) and SMS providers (interfaces `RefundGateway`, `SmsSender`), parked features branch, remaining feature list in the owner's plan.
