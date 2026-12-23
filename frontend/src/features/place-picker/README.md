# place-picker

**Purpose.** A window where a person chooses one place: search an address, touch the map, or drag the pin.

## How it should work

1. It opens on the saved place, or in the middle of İzmir.
2. From two letters on it looks for addresses, 300 ms after the last key.
3. Choosing an address moves the pin. A touch or a drag moves it too, and the address comes a moment later.
4. "Kaydet" gives the place to the screen that opened the window. This window saves nothing.

## Contract

- **Door:** `DriverCommuteLocationPicker` in `index.ts`
- **HTTP:** `GET /api/places/autocomplete`, `GET /api/places/{id}`, `GET /api/places/reverse`
- **Needs:** `commute`, `map`, `lib/api`, `lib/geo`, `lib/i18n`

## Must stay true

- One search and the choice after it have the same session number, the next search gets a new one. Google asks less money this way: `18a`
- The last thing the person did wins. A slow answer about an older place is thrown away: `18e`
- Only a chosen place can be saved: not the middle of the city, and not while a new address is on its way: `02c`, `18f`
- The list stays closed after a choice: `18a`, `18g`
- One word is asked once, and the window rests when nobody touches it: `18d`
- It works without the map and without the search: `18b`, `18c`

The numbers are scenarios in `e2e/screens`.

## Delete and rewrite when

- the same thing goes wrong twice. The window is small and needs only its door, this page and the scenarios.
- this was already done once, on 23 December 2026. The old one drew itself without end: one word, 47 searches in 15 seconds.

## Don't delete when

- "No addresses come": the server has no Google key, or the daily limit is used up.
- "The place moved after saving": see `commute`.

## Known gaps

- None known.
