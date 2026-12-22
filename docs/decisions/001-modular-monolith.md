# 1. One app with clear modules

22 December 2026. State: accepted.

**Problem.** `TransportService` has about 2,400 lines. Route offers, ride requests and trips are mixed, so a small change can break something far away.

**Choice.** Atla stays one app with one database, but the code is split into modules: route offers, ride requests, trips, stops, payments, events and companies. A module uses another module only through its interface, and a test checks this rule.

**Other options.**
- *Microservices:* every module is its own server. That means more servers, network errors between them, and harder payments. Atla has no users yet, so this is too much work for no gain.
- *Leave it:* cheap today, but every new feature gets slower.

**Cost.** The split takes days and gives no new feature. If one module needs its own server later, the interface is already there.
