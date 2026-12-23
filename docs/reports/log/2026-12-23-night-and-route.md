# Night and route

23 December 2026. State: draft.

**Problem.** At night the app could send a passenger to a dark side street. And if a driver left the route, the passenger got no message about it.

**What I did.**

- **Night rule.** From 22:00 to 06:00, Istanbul time, the app chooses only bus stops and main streets. The longest walk is 30% shorter. A passenger can still choose a side street, but must confirm a warning first.
- **"The driver left the route."** If the car is more than 500 m away for at least one minute, the passengers see a message. A passenger in the car is reminded to share the trip or to call 112. A waiting passenger reads that the driver can be late.
- **No false alarms.** The driver must be on the route first. One wrong GPS point is not enough, and the way to the start doesn't count.
- Everything about the live position is in one module now, `transport/live`. I deleted three older classes and wrote it again. The last position is still only in memory, never in the database.

**Proof.**

| Check | Before | After |
|---|---|---|
| Integration tests | 129 passed | 131 passed |
| Unit tests | 96 passed | 118 passed |
| Browser tests | 15 passed | 15 passed |

[CI run](https://github.com/enessyasar5-ui/atla-app/actions/runs/51202387822). The tests set their own time, so they give the same answer at noon and at night.

**What is still open.**

- I tested the route message only with made-up positions, not in a car. 500 m and one minute are my first guess.
- It works only while the driver's phone sends positions. If the phone is locked, a web page often stops. This is one reason for a real mobile app.
- Phone messages need push keys. Without them the message is only in the open app.
- We don't know which streets have light.

**Which part of the product does this help?** The pilot asks if people feel safe, and the night and a wrong turn are the moments when they ask it.
