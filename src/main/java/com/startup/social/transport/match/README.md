# match

Compares the two points of a passenger with the drivers on the road: where to get in, how far to walk, is there a seat.

- **Contract:** `Matches`. An impossible match stays in the list and says why (`NO_SEATS`, `PICKUP_TOO_FAR`, ...).
- **Table:** none.
- **Needs:** `trip`, `offer`, `stop`, `road`, and the "you can't stop here" reports of drivers.
- **Rules that must stay:** search and request use the same calculation, so a passenger never sees a stop that is refused later. The order is bus stop, main street, side street.
- **To replace it:** delete the classes, keep `Matches`, and write until `TransportIT` and `StopPointSelectorTest` are green.
- **Weak:** it looks at every active trip one by one. With many drivers this gets slow.
