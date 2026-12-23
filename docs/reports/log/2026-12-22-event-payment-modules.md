# Events, payments and subscriptions as modules

22 December 2026. State: draft.

**Problem.** One payment class knew events and subscriptions at the same time. To sell a third thing, I would have to change the code that handles money. Other parts of the app also read the event and subscription tables directly.

**What I did.**

1. 10 new tests describe the rules from the outside, with HTTP only: prices, packages, full events, company events, cancelling, plans.
2. Then I split the code into `event`, `payment` and `subscription`. Each has a half-page README.
3. The payment module only carries messages now. It asks every module "is this payment yours?", and the owner decides. A new paid feature needs one new class and no change in the payment code.
4. The boundary test also covers these three. 7 more tables have one owner now.

**What the tests found.** Starting a subscription without a plan ended with a server error. The same could happen when an admin forgot a field of a new event. Now the app says what is missing.

**Proof.**

| Check | Before | After |
|---|---|---|
| Integration tests | 82 passed | 92 passed |
| Unit tests | 85 passed | 87 passed |

[Old code](https://github.com/enessyasar5-ui/atla-app/actions/runs/51147043963): 9 of the 10 new tests pass, and the tenth finds the missing plan. [New code](https://github.com/enessyasar5-ui/atla-app/actions/runs/51148276656): all pass.

**What is still open.**

- A reservation that was never paid kept its place forever. I decided on 30 minutes the same evening. Nobody can pay in the app yet, so for now every place at a paid event opens again after that time.
- Who comes by car pays half, but nobody checks it.
- The data export still reads the reservations table directly.

**Which part of the product does this help?** The question "does somebody pay for it?". The way of paying can change now without touching events or subscriptions.
