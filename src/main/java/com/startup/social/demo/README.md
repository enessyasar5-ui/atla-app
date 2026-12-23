# demo

**Purpose.** A full app on my computer after one start: people, a company, events and a running ride. Also for the tests.

## How it should work

1. All switches are off. Then nothing in this package runs.
2. With the switches on, every start fills what is missing. Nothing comes twice.

## Contract

- **Java:** `DemoData`
- **Switches:** `APP_SEED_DEMO_DATA_ENABLED`, `APP_SEED_TRANSPORT_DEMO_ENABLED`, `APP_SEED_DEMO_ADMIN_ENABLED`
- **Tables:** it writes into the tables of other modules.

## Must stay true

- Off by default, because everybody knows the password `123456`: `DemoDefaultsTest`. CI also tries to log in to a fresh container.
- A second start changes nothing: `DemoDataIT`
- The app never uses this package: `ModuleBoundaryTest`

## Delete and rewrite when

- it doesn't fit the tables any more. No user data is in danger, so this is the cheapest module to write again.

## Don't delete when

- "The demo login fails": the switch is off. In a real environment this is correct.

## Known gaps

- It writes directly into the tables and not through the interfaces.
