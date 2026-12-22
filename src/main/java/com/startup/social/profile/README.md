# profile

The page about me: name, company, driver state and subscription in one view. Also my home and my work.

- **Contract:** `Profiles`.
- **Table:** none. Home and work are in the user row and change through `Accounts.lock`.
- **Needs:** `account`, `company`, `subscription`, `road`.
- **Rules that must stay:** company mode needs an active membership. The password never leaves the server.
- **To replace it:** delete the classes, keep `Profiles`, and write until `AccountIT` is green.
- **Weak:** a driver has a second home and work in the driver table.
