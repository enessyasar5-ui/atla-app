# payment

**Purpose.** To take a message from the payment company and trust it only when it is real. This module carries money and doesn't know what it is for.

## How it should work

1. A message comes with a signature. A wrong or missing one is refused.
2. The module asks every `PaymentTarget`: is this yours?
3. The owner compares the amount and changes its own state, once.

## Contract

- **Java:** `PaymentTarget`, `RefundGateway`, `PaymentWebhookVerifier`, `PaymentMessage`
- **HTTP:** `POST /api/payments/webhooks/iyzico`
- **Table:** none. Every module keeps its own payments.
- **Message:** `conversationId`, `status` (`SUCCEEDED` or `FAILED`), `paidPrice`, `providerPaymentId`, signed with HMAC-SHA256
- **Settings:** `APP_PAYMENT_WEBHOOK_SECRET`. Empty means that all messages are refused.
- **Error:** `PAYMENT_AMOUNT_MISMATCH`
- **Used by:** `event`, `subscription`

## Must stay true

- The same message counts once, also when it comes 10 times at once: `PaymentWebhookIT`
- A wrong amount changes nothing: `PaymentWebhookIT`
- It knows no other module: `ModuleBoundaryTest`
- A stand-in never says that money was sent: `RefundGatewayTest`

## Delete and rewrite when

- the real payment company is connected. The format of the message and the signature are our own today.

## Don't delete when

- "Something new should cost money": write one class for `PaymentTarget` in the new module. Nothing changes here.
- "A paid thing is not open": the owner of the thing is `event` or `subscription`.

## Known gaps

- iyzico is not connected. Its own message has no price in it, so the new code must first ask iyzico for the payment.
