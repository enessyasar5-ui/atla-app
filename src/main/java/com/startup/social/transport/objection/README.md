# objection

A passenger thinks that a forbidden place is a mistake and tells us.

- **Contract:** `StopObjections`. Only `match` uses it.
- **Table:** `stop_objections`.
- **Needs:** `road` (distance) and `shared`.
- **Rules that must stay:** an objection opens nothing by itself. Only a place that an admin approved is open, 30 m around it, and only for passengers who choose the place themselves. 5 objections per person and day.
- **To replace it:** delete the classes, keep `StopObjections`, and write until `OwnStopIT` is green.
- **Weak:** the passenger gets no answer when an admin decides.
