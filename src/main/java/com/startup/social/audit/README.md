# audit

Which admin decided what, and when.

- **Contract:** `Decisions`.
- **Table:** `admin_decisions`. Rows are only added. The code has no way to change or delete one.
- **Needs:** the name of the admin who is signed in.
- **Rules that must stay:** the decision and its record are saved together, or not at all.
- **To replace it:** delete the classes, keep `Decisions`, and write until `DecisionIT` is green.
- **Weak:** who can open the database can still change a row.
