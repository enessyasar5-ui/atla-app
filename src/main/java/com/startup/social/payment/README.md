# payment

Messages from the payment provider, and refunds. It carries the money, but it doesn't know what the money is for.

- **Contracts:** `PaymentTarget` (what can be paid for), `RefundGateway`, `PaymentWebhookVerifier`.
- **Tables:** none. Every module keeps its own payments.
- **Needs:** nothing from the other modules. `ModuleBoundaryTest` checks this.
- **Rules that must stay:** a message counts once, only with the right signature and the right amount (`PaymentMessage`).
- **To sell something new:** write a class that implements `PaymentTarget`. Nothing changes here.
- **To replace it:** write until `PaymentWebhookIT` is green.
- **Weak:** iyzico is not connected. The message has our own format.
