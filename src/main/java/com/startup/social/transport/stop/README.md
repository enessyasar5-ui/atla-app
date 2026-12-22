# stop

Saved stops, and points on the map that become a stop.

- **Contract:** `Stops`.
- **Tables:** `virtual_stops`, `stop_suggestions`.
- **Needs:** only `shared`.
- **Rules that must stay:** a person sees public stops, and company stops only of their own company.
- **To replace it:** delete the classes, keep `Stops`, and write until `TransportIT` is green.
- **Weak:** every ride creates new temporary stops, and nobody deletes the old ones.
