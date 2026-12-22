# AI Handoff

This repository is being shaped for rapid iteration with other AI coding agents. Use this file as the default context handoff.

## Product goal

Build an investor-demo-ready web product around:

- events
- reservations
- subscription plans
- employee/company context switching
- ride sharing and virtual stops

The first goal is not perfection. The goal is a stable base that can absorb frequent add/remove/change requests.

## Ground rules

1. Keep MySQL as the primary database.
2. Preserve the backend package structure unless a change clearly reduces confusion.
3. Prefer adding DTOs and docs over widening direct entity exposure.
4. Do not hardcode secrets in source files.
5. Respect the design palette in `docs/design-tokens.md`.
6. Keep changes scoped. Avoid speculative refactors.

## Current backend modules

- `controller`: REST API entry points
- `service`: business logic
- `repository`: Spring Data JPA repositories
- `entity`: persistence model
- `security`: JWT auth and Spring Security config
- `exception`: shared API error handling

## Known rough edges

- A committed frontend now exists under `frontend/`.
- Some endpoints accept JPA entities directly in request bodies.
- Route DTOs now expose origin/destination IDs and coordinates for map rendering.
- Demo data lives in the `demo` package and is off by default. Schema changes need a new Flyway file in `src/main/resources/db/migration`.
- There is little automated test coverage.

## Best next tasks for another AI

1. Replace direct entity request payloads with explicit request DTOs.
2. Add Swagger/OpenAPI or equivalent API discoverability.
3. Add a thin automated test layer around auth, events, and reservations.
4. Improve frontend edge-case handling and loading states.
5. Add investor-demo walkthrough copy and scenario checks.

## Backend startup notes

- Use Java 21.
- Use MySQL.
- Configure secrets through environment variables.
- On Windows, prefer `scripts/maven.ps1` and `scripts/run-backend.ps1`.
