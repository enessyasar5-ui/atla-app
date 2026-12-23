# notice

**Purpose.** A person hears about a decision, also when the phone was off.

## How it should work

1. A module sends one of the fixed messages.
2. It is saved and shown in the profile. Then `push` tries to send it to the phone.

## Contract

- **Java:** `Notices`
- **HTTP:** `GET /api/notices`, `POST /api/notices/read`
- **Table:** `user_notices`
- **Needs:** `account`, `feature/push`
- **Screen:** `frontend/src/features/notices`

## Must stay true

- Only fixed texts. Nobody can send free text to a person: `NoticesTest`
- The reported person never gets a message about a report: `DecisionIT`

## Delete and rewrite when

- messages need an e-mail or a second language on the phone.

## Don't delete when

- "The message is in the profile but not on the phone": see `feature/push`.
- "A new message is needed": add one line to `Kind`.

## Known gaps

- The text on the phone is always Turkish.
