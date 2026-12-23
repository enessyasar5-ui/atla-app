# road

**Purpose.** Can a car stop here, and which way does it go? Nobody should wait next to a motorway.

## How it should work

1. Google gives the way and the steps in Turkish text.
2. `RoadRules` reads the text and says for every part: never, only at a bus stop, unclear, side street or fine.
3. `StopPointSelector` takes the best allowed place near the passenger.
4. From 22:00 to 06:00 (İstanbul) the app chooses no side streets, and the walk is 30% shorter.

## Contract

- **Java:** `RoadRules`, `RouteGeometryService`, `RoadSnapService`. Helpers without state: `StopPointSelector`, `OwnStop`, `NightRule`, `BusStopIndex`, `RoutePolylineMatcher`.
- **HTTP:** none
- **Table:** none. The bus stops are in `src/main/resources/data/eshot-duraklar.csv`.
- **Flag:** `night-rule`
- **Settings:** `APP_NIGHT_FROM`, `APP_NIGHT_UNTIL`, `APP_TRANSPORT_BUS_STOP_ONLY_ROADS`, the daily limits `APP_GOOGLE_DAILY_LIMIT_...`
- **Needs:** Google. Without it there is a straight line.

## Must stay true

- If in doubt, the app doesn't stop: `RoadRulesTest`, `RoadRulesFieldTest`
- Motorway, ramp, bridge, tunnel and junction are always "never": `RoadRulesIzmirTest`
- Altınyol is unclear, not forbidden. This is a decision of the owner: `RoadRulesTest`
- It knows nothing about drivers and passengers: `ModuleBoundaryTest`

## Delete and rewrite when

- Google changes its texts and many roads are read wrongly,
- the app goes to another city or country. The rules know only Turkish and İzmir.

## Don't delete when

- "One road is wrong": add this road to `RoadRulesIzmirTest` and fix the one rule.
- "One place is dangerous, but the road is fine": that is a report in `feature/hazard`.
- "One forbidden place is fine": that is an exception in `transport/objection`.
- "The app refuses too much": this is the price of rule one. Ask the owner before you change it.

## Known gaps

- Google gives no road type. We don't know if a street has light.
- More: [transport-stop-rules](../../../../../../../../docs/transport-stop-rules.md) (Turkish).
