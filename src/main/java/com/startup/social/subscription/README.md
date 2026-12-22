# subscription

The passenger subscription: plans, buying one, and the question "is it valid now?".

- **Contract:** `Subscriptions`.
- **Tables:** `subscription_plans`, `subscriptions`, `subscription_transactions`.
- **Needs:** `payment`.
- **Rules that must stay:** the time starts with the payment. Who renews early keeps the days that are left.
- **To replace it:** delete the classes, keep `Subscriptions`, and write until `PaymentWebhookIT`, `EventIT` and `AccessControlIT` are green.
- **Weak:** the status is text ("ACTIVE") and not a fixed list. There is no automatic renewal.
