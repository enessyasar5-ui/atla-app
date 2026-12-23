# safety

**Purpose.** Somebody at home can follow the ride. In an emergency the passenger reaches help with one button.

## How it should work

1. In an accepted ride, the passenger or the driver makes a link. It lives 6 hours or until the ride ends.
2. Who has the link sees the first name, the car, the plate and the position, without an account.
3. The emergency button is pressed for 3 seconds, and the phone calls 112. The person in the profile gets an SMS when an SMS service is connected.

## Contract

- **Java:** `TripSafety`, `SmsSender` (one method, for the SMS company)
- **HTTP:** `POST /api/safety/share-links`, `GET /api/public/trip-share/{token}`, `POST /api/safety/emergency`, `/api/safety/emergency-contact`
- **Table:** `trip_share_links`. The contact is in `users`.
- **Flag:** `trip-safety`
- **Setting:** `APP_PUBLIC_BASE_URL`
- **Errors:** `RIDE_NOT_APPROVED`, `LINK_EXPIRED`, `INVALID_PHONE`
- **Needs:** `transport/request`, `transport/trip`, `transport/live`, `driver`, `account`
- **Screen:** `frontend/src/features/trip-safety`

## Must stay true

- No link before the driver says yes, because it shows the live position: `RideFeaturesIT`, `DriverHomeIT`
- The link shows only the first name and no phone number: `AccessControlIT`
- It never says "SMS sent" when no SMS was sent: `RideFeaturesIT`

## Delete and rewrite when

- a link works after the ride.

## Don't delete when

- "The SMS doesn't arrive": no SMS company is connected. Write a class for `SmsSender`, nothing else changes.
- "The map in the link is empty": see `transport/live`.

## Known gaps

- SMS is not connected.
