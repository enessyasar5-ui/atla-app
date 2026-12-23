# ride-passenger

**Purpose.** The screen of a passenger: say where you go, find a driver, ask for a seat, ride.

## How it should work

1. "İşe" and "Eve" set both ends at once, from the saved home and work. If one is missing, the place picker opens.
2. "Sürücüleri bul" saves the pickup as a stop, looks for drivers, and tells drivers nearby that somebody waits.
3. "Rotayı göster" shows one ride on the map. Only after that a request can be sent.
4. A request waits until the driver answers. The screen asks the server every five seconds.
5. After "yes" the passenger sees the car, the plate, the code for the driver, and the car on the map.

## Contract

- **Door:** `PassengerTransportView` in `index.ts`
- **HTTP:** `GET /api/routes/requests?scope=passenger`, `POST /api/routes/matches`, `POST /api/routes/requests`, `PATCH /api/routes/requests/{id}/status`, `POST /api/routes/requests/{id}/boarding`, `POST /api/stops/suggestions`, `POST /api/intents`, `PATCH /api/me/commute-locations`
- **Address:** `/transport?to=lat,lng` comes from an event and searches at once
- **On the phone:** `savedVirtualStop` in local storage
- **Needs:** `commute`, `live-location`, `map`, `place-picker`, `boarding-pin`, `own-stop`, `trip-safety`, `lib/api`, `lib/geo`, `lib/i18n`, `lib/ride-context`, `lib/ride-labels`, `components/bottom-sheet`, `store/app-store`

## The parts

| File | Owns |
|---|---|
| `passenger-ride.tsx` | Which part is on the screen, and the message |
| `use-ride-places.ts` | Both ends of the ride and the saved stop |
| `use-driver-search.ts` | The search. A result counts only for the two places it was made for |
| `use-seat-request.ts` | Sending the request, and every "no" of the server in simple words |
| `search-panel.tsx`, `match-list.tsx`, `confirm-match.tsx`, `accepted-ride.tsx`, `my-requests.tsx` | One part of the screen each. They get data and tell what was touched |

## Must stay true

- No place is made up. If home or work is missing, the app asks: `01`, `02c`, `08b`
- After a reload the ride still goes between the saved places: `02b`
- "No connection" never looks like "no drivers": `03c`
- No second request to the same driver while the first one waits: `05a`
- The code is shown until the passenger is in the car, and then it goes away: `07a`
- After a cancel the old list goes away, because the route of the driver may be new: `06`
- A request can't be sent while the own stop is not allowed or not confirmed: `05c`

The numbers are scenarios in `e2e/screens`.

## Delete and rewrite when

- the steps of the passenger change, for example a request without looking at the map.
- one part only: delete that file. The table says what it owns.

## Don't delete when

- "No drivers": the server chooses them, see `transport/match`. Is a driver driving now?
- "The request is refused": the text comes from the server, see `transport/request`.
- "The walk is too long": 300, 600 and 1000 metres are a choice of the owner, not a mistake.

## Known gaps

- A waiting request shows the word `PENDING`.
- "Biniş onaylandı" is written, but the part that shows messages is hidden at that moment.
