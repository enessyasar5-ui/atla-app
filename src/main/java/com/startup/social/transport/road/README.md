# road

Everything about the road itself. It knows nothing about drivers or passengers.

- **Contracts:** `RoadRules` (can a car stop here?), `RouteGeometryService` (the way from A to B), `RoadSnapService` (the nearest road).
- **Table:** none. The list of İzmir bus stops is a file.
- **Needs:** Google, with a daily limit. Without Google it uses a simpler line.
- **Rule that must stay:** if in doubt, the car doesn't stop. More in [transport-stop-rules](../../../../../../../../docs/transport-stop-rules.md) (Turkish).
- **To replace it:** `RoadRules` was already deleted and written again once ([report](../../../../../../../../docs/reports/2026-12-22-transport-modules.md)). Keep the interface and write until the three `RoadRules...Test` classes are green.
- **Weak:** Google gives no road type, so the rules read Turkish text. Another country needs other rules.
