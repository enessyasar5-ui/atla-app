# subscription

**Purpose.** Passengers pay for the app and not for the driver. This difference keeps the app legal, so it is important.

## How it should work

1. The passenger chooses a plan and pays.
2. The time starts with the payment. Who pays early keeps the days that are left.
3. Without a valid subscription, a private ride can't be asked for. Company rides are free.

## Contract

- **Java:** `Subscriptions`
- **HTTP:** `GET /api/subscriptions/plans`, `POST /api/subscriptions/checkout/init`
- **Tables:** `subscription_plans`, `subscriptions`, `subscription_transactions`
- **Needs:** `account`, `payment`

## Must stay true

- The time starts with the payment, not with the button: `PaymentWebhookIT`
- The same payment gives one period: `PaymentWebhookIT`

## Delete and rewrite when

- there is an automatic renewal. The states are only text today, and that is too weak for it.

## Don't delete when

- "The passenger paid and can't ride": did the message of the payment company arrive? See `payment`.
- "The price is wrong": plans are data. Add a new Flyway file.

## Known gaps

- No automatic renewal.
