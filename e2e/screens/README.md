# Screen scenarios

The ride screen, the events and the profile, played like a person would, with a fake server, a fake map, a fake live connection, a fake position and a clock that stands still. No backend, no database, no Google key. Nothing leaves the computer.

They are the ruler for `ride-passenger`, `ride-driver`, `map`, `live-location`, `place-picker` and `commute` in `frontend/src/features`. If you delete a part of the screen and write it again, these must stay green **without a change**.

| File | What |
|---|---|
| `passenger.scenarios.ts`, `driver.scenarios.ts`, `shared.scenarios.ts`, `pages.scenarios.ts` | The scenarios, as data: what the server says, what the person does, what must be true |
| `data.ts` | The people, places and rides of the fake server |
| `stage.ts`, `fake-maps.js`, `fake-browser.js` | The fake world |
| `scenario.ts` | Plays a scenario |
| `compare.mjs` | Old version against the files as they are now |
| `break.mjs` | Breaks the app on purpose |
| `pictures.mjs` | Makes the pictures of the main README. Run it when these screens change |

## Run

From `e2e/`:

```
npx playwright test -c screens                      # all, less than a minute
npx playwright test -c screens -g " 07a "           # one
node screens/compare.mjs origin/main                # is every step the same as on main?
node screens/break.mjs                              # do the scenarios still see a mistake?
```

`compare.mjs` looks at the page, every request, every live message, everything drawn on the map and a picture of the screen, after every step. When you only move code, it must say `0 different`. When you change something on purpose, read the list: only your change may be on it.

`break.mjs` finds the place to break by its text. If you wrote that place again, give it the new text. Don't delete the line.

## Rules

- A scenario names only what a person or the server can see. No component names, no CSS classes.
- The fake server answers only what the scenario tells it. A request without an answer makes the scenario red.
- No retries. The clock is fake, so a scenario that fails sometimes is broken.
- New behaviour: first the scenario, see it red, then the code.
- The answers in `data.ts` are written by hand. They don't prove that the real server says the same. `docs/openapi.json` and the tests in `e2e/tests` do that.
