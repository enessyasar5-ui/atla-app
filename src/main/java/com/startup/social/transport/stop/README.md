# stop

**Purpose.** Places where people get in and out. Some are public, some belong to one person.

## How it should work

1. Everybody sees public stops. Company stops are only for the company.
2. A point on the map becomes a temporary stop. It belongs to the person who chose it.

## Contract

- **Java:** `Stops`
- **HTTP:** `GET /api/stops`
- **Tables:** `virtual_stops`, `stop_suggestions`
- **Needs:** `shared` (company membership)

## Must stay true

- Nobody sees or uses a temporary stop of another person. The answer is "not found", so nobody can try numbers and find homes: `AccountIT`, `DriverHomeIT`

## Delete and rewrite when

- the difference between "public" and "belongs to a person" becomes unclear again. This mistake once showed the homes of drivers.

## Don't delete when

- "The stop is at a dangerous place": this module doesn't know roads. See `transport/road`.
- "My stop is missing": temporary stops of others are hidden on purpose.

## Known gaps

- Old temporary stops are never deleted.
