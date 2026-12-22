# Social

Backend-first Spring Boot project for a social, events, and shared transport product. The current codebase already covers auth, events, reservations, subscriptions, driver flows, stops, and route offers. The next milestone is to put a real frontend on top of this API without losing the ability to iterate quickly with AI help.

## Current state

- Full-stack demo baseline. Spring Boot backend and a Vite + React frontend now live in the same repository.
- Database: MySQL
- Runtime: Java 21
- Build: Maven
- Auth: JWT bearer token
- Demo data: off by default, see "Demo accounts"

## Project layout

- `src/main/java/com/startup/social`: application code
- `src/main/resources`: Spring Boot config
- `frontend`: React investor-demo frontend
- `AGENTS.md`: short AI map for repo-specific guidance
- [`ARCHITECTURE.md`](ARCHITECTURE.md): design, code quality, tests and known weak points
- [`docs/decisions`](docs/decisions/README.md): the big choices and why
- [`docs/reports`](docs/reports/README.md): what changed, the proof, and what is still open
- `docs/api-surface.md`: endpoint and flow summary
- `docs/architecture.md`: system shape and domain map
- `docs/ai-handoff.md`: rules and context for another AI
- `docs/design-tokens.md`: UI palette and product tone
- `docs/roadmap.md`: current phase and next work
- `docs/task-template.md`: copyable task format for another AI
- `scripts/maven.ps1`: local Maven wrapper for Windows
- `scripts/run-backend.ps1`: starts the backend with local settings

## Environment variables

Copy `.env.example` into your own shell environment or IntelliJ Run Configuration.

- `APP_DB_URL`
- `APP_DB_USERNAME`
- `APP_DB_PASSWORD`
- `APP_PORT`
- `APP_CORS_ALLOWED_ORIGINS`
- `APP_JWT_SECRET`
- `APP_JPA_DDL_AUTO`
- `APP_JPA_SHOW_SQL`

## Local run

Windows PowerShell:

```powershell
$env:APP_DB_PASSWORD='your-mysql-password'
.\scripts\run-backend.ps1
```

Build only:

```powershell
$env:APP_DB_PASSWORD='your-mysql-password'
.\scripts\maven.ps1 clean compile
```

Frontend development server:

```powershell
cd frontend
npm install
npm run dev
```

LAN test on another device:

```powershell
# Backend
$env:APP_DB_PASSWORD='your-mysql-password'
.\scripts\run-backend.ps1

# Frontend
cd frontend
npm run dev
```

Then open `http://<your-computer-ip>:5173` from a phone or another laptop on the same Wi-Fi.
The frontend will call `http://<your-computer-ip>:8080` automatically unless `VITE_API_BASE_URL` is set.

## Demo accounts

Created only when `APP_SEED_DEMO_DATA_ENABLED=true` (local and test use). The company is made up:

- `demo@ornek-sirket.example` / `123456`
- `driver@ornek-sirket.example` / `123456`

## Priority next steps

1. Replace direct entity request bodies in some controllers with dedicated request DTOs.
2. Add a thin automated test layer for auth, event listing, and reservation flow.
3. Add demo-safe empty states and walkthrough notes for every key screen.
4. Tighten frontend data refresh and edge-case handling.
5. Add Swagger/OpenAPI for faster AI onboarding.

## Docker ports

`docker-compose.yml` reads `FRONTEND_PORT` (8088) and `BACKEND_PORT` (8081, bound to 127.0.0.1 only) from `.env`. Run a second copy on the same machine with a different project name, e.g. `docker compose -p social-dev up -d --build`.

## Error handling (API)

Every error response has the same JSON shape:

```json
{ "timestamp": "...", "status": 409, "error": "Conflict", "code": "EVENT_FULL", "message": "...", "fieldErrors": {}, "traceId": "a1b2c3d4" }
```

| Status | Meaning | Example `code` |
|---|---|---|
| 400 | Invalid input (missing/invalid field, malformed JSON, unknown value) | `VALIDATION_FAILED` (+ `fieldErrors`), `MALFORMED_REQUEST`, `INVALID_PARAMETER`, `INVALID_CONTEXT`, `BAD_REQUEST` |
| 401 | Not signed in or token invalid | `UNAUTHORIZED` |
| 403 | Signed in but not allowed | `FORBIDDEN`, `DRIVER_NOT_APPROVED`, `DRIVER_PROFILE_REQUIRED`, `COMPANY_MEMBERSHIP_REQUIRED`, `OTHER_COMPANY`, `SUBSCRIPTION_REQUIRED` |
| 404 | Record not found | `NOT_FOUND` |
| 409 | Valid request that conflicts with the current state | `EVENT_FULL`, `ALREADY_RESERVED`, `EVENT_PAST`, `EMAIL_IN_USE`, `PLATE_IN_USE`, `TRIP_NOT_STARTED`, `NOT_ENOUGH_SEATS`, `ALREADY_REQUESTED`, `CANDIDATE_EXPIRED`, `CONFLICT` |
| 429 | Too many login attempts | — |
| 500 | Unexpected error (a bug) | `INTERNAL_ERROR` + `traceId` |

Rules for backend code (package `com.startup.social.exception`):

- Throw `BadRequestException`, `UnauthorizedException`, `ForbiddenException`, `NotFoundException` or `ConflictException`.
  An optional first argument sets the `code`: `new ConflictException("EVENT_FULL", "Event capacity is full")`.
- Do **not** throw `IllegalStateException` / `IllegalArgumentException` for user errors: any exception that is not one
  of the classes above is treated as a bug and returns 500.
- Parse enum values from the client with `EnumParam.parse(Type.class, raw, "field")` (unknown value → 400, not 500).
- Database unique-key violations return 409 automatically.
- A 500 response contains only a generic message and a random 8-character `traceId`; no SQL, stack trace, class name,
  path or user data. Search the server log for `traceId=<id>` to find the details. Raw SQL messages are not logged
  for unique-key violations (only the constraint name), because they can contain personal data.

Frontend code should branch on `code`, not on the `message` text (see `apiError()` in `frontend/src/lib/api.ts`).
