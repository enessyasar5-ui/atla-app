# The screens of Atla!

React 18, TypeScript, Vite and Tailwind 4. The map is Google Maps, the live position comes over STOMP on `/ws`.

## Where things are

| Folder | What |
|---|---|
| `src/pages` | One file for each address. A page decides what is shown and leaves the work to a feature |
| `src/features` | One folder for each feature. The bigger ones have a door (`index.ts`) and a page (`README.md`) |
| `src/components` | The frame, the menu, the sheet from below |
| `src/lib` | Server calls, geometry, texts, colours. Knows nothing of the folders above |
| `src/types/api.ts` | What the server sends. A test compares it with `docs/openapi.json` |
| `src/store` | Who is signed in, language, theme |

To find a feature, start with [docs/features](../docs/features/README.md), then read the page in its folder.

## Run

```powershell
npm install
npm run dev        # http://localhost:5173, sends /api and /ws to the server on 8080
```

The map needs `VITE_GOOGLE_MAPS_API_KEY` in `frontend/.env` (see `.env.example`). Without it the screens show a simple picture of the route, and everything else works.

## Check

```powershell
npx tsc -b --force
npm test           # small tests: geometry, texts, borders between features, contract with the server
npm run lint       # one warning is enough to stop a pull request
cd ../e2e; npx playwright test -c screens
```
