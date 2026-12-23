# map

**Purpose.** Draws the ride on Google Maps. If Google doesn't load, it draws a simple picture, and the ride goes on.

## How it should work

1. The driver sees the whole route, the stops with numbers, the people who wait, and their own position.
2. While choosing a road, the other roads are grey under the chosen one. A touch on a grey road chooses it.
3. The passenger sees three parts: walk, drive, walk. The walks are dotted.
4. The panel covers the lower half of the screen, so everything must fit in the upper half.

## Contract

- **Door:** `DriverLiveMap`, `PassengerDragMap`, `PinMap`, `googleMapsRouteUrl` in `index.ts`
- **Window event:** `atla:map-focus` with two places. The passenger map zooms to them.
- **Setting:** `VITE_GOOGLE_MAPS_API_KEY`
- **Needs:** `lib/geo`, `lib/ride-labels`, `lib/brand`, `lib/i18n`

## Must stay true

- The passenger never sees the way before the pickup. It may lead to the driver's home: `04a`
- The app works without Google: `09`, `09b`
- When a new route comes, the old drawing goes away: `11`
- A stop far from the road still lies on the line: `geo.test.ts`

The numbers are scenarios in `e2e/screens`.

## Delete and rewrite when

- Google turns off `Marker` or `DirectionsService`. Both are old already. The new marker needs a Map ID.
- you want another map company. Then only this folder changes.

## Don't delete when

- "The map is grey" or "simple view": the key is missing, or Google refuses it. Look in the browser console first.
- "The route is a straight line": the server has no Google key, so it sends no road.
- "The driver's position doesn't move": that is `live-location`.
- "The stop is in a wrong place": the server chooses it, see `transport/match` and `transport/road`.

## Known gaps

- No test sees a real Google map. The scenarios check what the app asks Google to draw.
- Dragging a pin in `PassengerDragMap` works only in the simple picture, without Google.
- If Google fails once, the simple picture stays until the page is loaded again.
