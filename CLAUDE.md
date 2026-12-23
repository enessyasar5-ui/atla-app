# CLAUDE.md

Start with `docs/claude-handoff.md` (current state, invariants, tests), then `AGENTS.md` and the documents it references.

## Project intent

Atla! connects people who drive to work with people who go the same way. Spring Boot backend, React frontend. Optimize for fast iteration, safe changes, and easy handoff.

## Rules

- Keep MySQL.
- Use Java 21.
- Do not hardcode secrets.
- Respect `docs/design-tokens.md`.
- Prefer DTOs over exposing entities.
- Keep tasks small and verifiable.

## Read next

1. `README.md`
2. `ARCHITECTURE.md`
3. `docs/api-surface.md` and `docs/openapi.json`
4. `docs/roadmap.md`
