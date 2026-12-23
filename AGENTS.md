# AGENTS.md

Atla! connects people in İzmir who drive to work with people who go the same way. It isn't a taxi. Safety comes before speed, and speed before features.

## Read first

1. `docs/claude-handoff.md`: the state, the rules that must stay, how to test
2. `ARCHITECTURE.md`: how it is built and what is weak
3. `docs/features/README.md`: find the feature, and find out if the code or the contract is wrong
4. The `README.md` in the module you change. If your change makes it wrong, change it too (`ModulePagesTest`)
5. `docs/design-tokens.md` for any screen

## Rules

- Java 21, MySQL. No secrets in files.
- Use a module only through its interface. Don't add names to the lists in `ModuleBoundaryTest`.
- A module that doesn't work is deleted and written again from its tests (`docs/decisions/002`). But first read "Don't delete when" on its page: often a setting, another module or the contract is the reason.
- A change in the tables is a new Flyway file. Never edit an old one.
- A change in the API is also a change in `docs/openapi.json` (`ApiContractIT`).
- A new table with personal data needs a `PersonalData` class, so that "delete my account" stays true.
- Don't skip or weaken a test to make it green.

## Commands (Windows PowerShell)

```powershell
.\scripts\maven.ps1 test
.\scripts\run-backend.ps1
cd frontend; npx tsc -b --force; npx vite build
```
