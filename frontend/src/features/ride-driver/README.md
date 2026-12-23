# ride-driver

**Purpose.** The screen of an approved driver: choose a road, drive, pick people up, see the result.

## How it should work

1. At rest: two buttons, to work and to home. Both need the saved places.
2. The server gives up to a few roads. The one Google recommends is already chosen, another one is a touch away.
3. "Sürüşü Başlat" saves the road and starts the trip.
4. A new request opens the panel, and the phone shows a message. The driver says yes or no.
5. At a stop the passenger says a code. Nobody there: wait three minutes, then go on.
6. At the end the driver sees passengers, points and kilometres.

## Contract

- **Door:** `DriverTransportView` in `index.ts`
- **HTTP:** `GET /api/routes/mine`, `GET /api/routes/requests?scope=driver`, `GET /api/drivers/me`, `POST /api/routes/candidates`, `POST /api/routes`, `POST /api/routes/{id}/start`, `PATCH /api/routes/{id}/end`, `PATCH /api/routes/{id}/seats`, `PATCH /api/routes/requests/{id}/status`, `POST /api/routes/requests/{id}/wait`, `POST /api/routes/requests/{id}/no-show`, `POST /api/intents/{id}/accept`, `PATCH /api/me/commute-locations`
- **Needs:** `commute`, `live-location`, `map`, `place-picker`, `boarding-pin`, `own-stop`, `stop-hazards`, `trip-safety`, `lib/api`, `lib/brand`, `lib/geo`, `lib/i18n`, `lib/points`, `lib/ride-context`, `lib/ride-labels`, `components/bottom-sheet`, `store/app-store`

## The parts

| File | Owns |
|---|---|
| `driver-ride.tsx` | Which of the four screens is shown |
| `use-driver-trip.ts` | The route of the driver, the requests, the answers, the seats, the end |
| `use-route-choice.ts` | The roads to choose from, and starting the trip |
| `idle-screen.tsx`, `route-choice-screen.tsx`, `active-trip-screen.tsx`, `summary-screen.tsx` | One screen each |
| `notify.ts` | The message of the phone |
| `driver-message.tsx` | The short message above everything |
| `labels.ts`, `parts.tsx` | Short texts and small pieces they share |

## Must stay true

- The driver never sees the code of a passenger, only a field to type it. The server doesn't send it (`AccessControlIT`), and the screen wouldn't show it: `13c`
- The road that is saved is the road that was chosen: `12a`
- When the server refuses new seats, the old number comes back: `15`
- A new request is never missed. The panel opens and a message stands on the screen, also when the phone refuses notifications: `13`, `13b`
- When something fails, the driver reads why, above the map and the panel: `12b`, `15`, `19`
- Google Maps opens with every stop: `13`

The numbers are scenarios in `e2e/screens`.

## Delete and rewrite when

- the driver should do something in another order, for example choose the seats after the start.
- one screen only: delete that file. The table says what it owns.

## Don't delete when

- "There is only one road, and it is straight": the server has no Google key.
- "The passenger isn't there but I can't go on": three minutes is a rule of the server too, see `transport/request`.
- "The points are wrong": the server counts them, see the `driver` module. This screen only multiplies for the last page.

## Known gaps

- `labels.ts` has other short forms than `lib/ride-labels` ("150m" and "150 m").
