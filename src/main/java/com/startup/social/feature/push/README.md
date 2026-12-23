# push

**Purpose.** A message on the phone, also when the app is closed.

## How it should work

1. The person allows messages in the profile, and the browser gives an address.
2. Other modules send a short text. It is encrypted and sent in the background.
3. If the address is dead (404 or 410), it is deleted.

## Contract

- **Java:** `Pushes`
- **HTTP:** `GET /api/push/public-key`, `POST /api/push/subscriptions`, `DELETE /api/push/subscriptions`
- **Table:** `push_subscriptions`
- **Flag:** `push`
- **Settings:** `APP_PUSH_VAPID_PUBLIC_KEY`, `APP_PUSH_VAPID_PRIVATE_KEY`, `APP_PUSH_SUBJECT`
- **Error:** `INVALID_SUBSCRIPTION`
- **Used by:** `request`, `live`, `notice`
- **Screen:** `frontend/src/features/push`, `frontend/public/sw.js`
- **Needs:** `account`

## Must stay true

- An error here never stops a ride: `PushServiceTest`
- A device is deleted only by its owner: `RideFeaturesIT`
- The encryption follows RFC 8291: `WebPushCryptoTest`

## Delete and rewrite when

- the app gets a native shell. Phones then need other messages (FCM, APNs). Keep `Pushes` and write a new inside.

## Don't delete when

- "No message arrives": check in this order: are the keys set, did the person allow it, is it an iPhone without the app on the home screen?
- "An important message was lost": push is never sure. Important things also go through `notice`.

## Known gaps

- Sending to a real phone is not tested.
- Never change the keys after the start: everybody has to allow messages again.
