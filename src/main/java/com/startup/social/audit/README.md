# audit

**Purpose.** Later we can answer the question: which admin decided this, and when?

## How it should work

1. Every module that lets an admin decide writes one line in the same transaction.
2. The admin page shows the last decisions.

## Contract

- **Java:** `Decisions`
- **HTTP:** `GET /api/admin/decisions`
- **Table:** `admin_decisions`
- **Needs:** `account`

## Must stay true

- The decision and the line are saved together or not at all: `DecisionIT`
- The code can only add lines, never change or delete them: `DecisionRepositoryTest`

## Delete and rewrite when

- the lines must be safe also from people who can open the database.

## Don't delete when

- "A decision is missing": the module that made it forgot to call `Decisions.record`. Fix it there.

## Known gaps

- Who can open the database can change a line.
