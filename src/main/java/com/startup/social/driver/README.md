# driver

Drivers, their cars and their points.

- **Contracts:** `Drivers` (application, review, "is this an approved driver?") and `DriverPoints` (earn, spend).
- **Tables:** `driver_profiles`, `vehicle_profiles`, `driver_point_transactions`.
- **Needs:** `road` (nearest road for home and work), `event` (venues that take points), `audit`, `notice`.
- **Rules that must stay:** only an admin approves. A plate belongs to one driver. No points without a passenger who got in. The same points can't be spent twice. Points never become money.
- **To replace it:** delete the classes, keep the two interfaces, and write until `DriverIT`, `DecisionIT`, `AdminIT` and `ConcurrencyIT` are green.
- **Weak:** the driver can say "a company manages me" without a check. The licence is not checked with an outside service.
