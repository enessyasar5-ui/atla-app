# event

Events, venues, and a place at an event: reserve, pay, cancel.

- **Contracts:** `Events`, `Venues`, `Reservations`.
- **Tables:** `events`, `event_packages`, `event_stages`, `venues`, `reservations`, `payment_transactions`.
- **Needs:** `payment` (messages and refunds) and the company membership.
- **Rules that must stay:** the last place goes to one person. A place that is not paid within 30 minutes is free again. The package decides the price. A payment that arrives after a cancellation doesn't open the place again. A refund that wasn't sent is shown as waiting.
- **To replace it:** delete the classes, keep the three interfaces, and write until `EventIT`, `PaymentWebhookIT` and `ConcurrencyIT` are green.
- **Weak:** who comes by car pays half, but nobody checks if they really bring people.
