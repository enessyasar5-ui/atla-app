# event

**Purpose.** People go to an event together. The app sells places and gives them back.

## How it should work

1. A person takes a place. The package decides the price, and who comes by car pays half.
2. A place that is not paid within 30 minutes is free again. Sponsored places are confirmed at once.
3. More than 24 hours before the event, a cancellation gives the money back. Later, only the place is free again.

## Contract

- **Java:** `Events`, `Venues`, `Reservations`
- **HTTP:** `GET /api/events`, `POST /api/events`, `GET /api/events/{id}`, `/api/venues`, `/api/reservations`, `POST /api/payments/checkout/init`
- **Tables:** `events`, `event_packages`, `event_stages`, `venues`, `reservations`, `payment_transactions`
- **Settings:** `APP_RESERVATIONS_PAY_WITHIN_MINUTES`, `APP_RESERVATIONS_FREE_CANCEL_HOURS`
- **Errors:** `EVENT_FULL`, `EVENT_PAST`, `ALREADY_RESERVED`, `PACKAGE_REQUIRED`, `RESERVATION_EXPIRED`, `NOT_CANCELLABLE`
- **Needs:** `account`, `payment`
- **Screens:** `frontend/src/pages/event-detail-page.tsx`, `frontend/src/features/reservation-cancel`

## Must stay true

- The last place goes to one person: `ConcurrencyIT`
- A payment that comes too late doesn't open the place again: `PaymentWebhookIT`
- Money that wasn't sent back is shown as waiting: `PaymentWebhookIT`
- A company event is only for the company: `EventIT`

## Delete and rewrite when

- places or prices are wrong in a way that a test can show,
- the way of selling changes (seats with numbers, for example).

## Don't delete when

- "Every paid place is lost after 30 minutes": there is no payment button yet. iyzico is not connected, so this is correct.
- "The refund doesn't arrive": see `RefundGateway` in `payment`.
- "Nobody drives to the event": see `transport/offer`.

## Known gaps

- Nobody checks if a person who paid half really brings people.
