# pairing

Who can ride with whom.

- **Contract:** `Pairing`. The module asks for past rides with `SharedRides`, and the `request` module answers.
- **Table:** `user_blocks`.
- **Needs:** `account`.
- **Rules that must stay:** a block works in both directions, and nobody is told about it. You can block only a person you had a ride request with. The same two people don't ride together all the time: after 3 rides in 14 days the driver is last in the list, after 5 the app doesn't suggest the driver for a while.
- **Settings:** `app.pairing.days`, `app.pairing.often-after`, `app.pairing.stop-after`. Flags: `user-block`, `repeat-limit`.
- **To replace it:** delete the classes, keep the two interfaces, and write until `PairingIT` is green.
- **Weak:** going to work and back is two rides, so two people reach the limit in three days. A block doesn't cancel a ride that is already approved.
