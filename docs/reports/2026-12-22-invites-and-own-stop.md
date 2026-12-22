# Two features: join a company, choose your own stop

22 December 2026. State: draft.

## Join a company with a code

**Problem.** After the security step, new users had no way to join their company.

**What it does.** An admin makes a code, and the employee types it in the profile. Every code has an end date and a number of uses, and it can be cancelled. Somebody who is removed from the company loses the company rides at once. I chose codes for the test phase. Checking the company e-mail can come later.

**Tests.** 7 with a real database, for example: five people want the last use of a code, or one person tries two codes at the same moment. After 10 wrong codes the person has to wait.

## Choose your own stop

**Problem.** The app chooses the place to get in. Sometimes the passenger knows a better one, and sometimes the app can't know what kind of road it is.

**What it does.** The passenger can say "pick me up exactly where I marked". There are three answers:

| Place | Answer |
|---|---|
| City street, service road, side street | yes |
| Unclear road, also Altınyol | only after a warning that the passenger confirms |
| Motorway, ramp, bridge, tunnel, junction, other fast roads | no, with the reason |

After a "no", the passenger can press "Do you think this is a mistake?". We get a message, but the place stays closed until an admin agrees. The driver sees that the passenger chose the stop, and can decline.

**My decision about Altınyol.** It is a big area and not everything there is a fast road, so it is "unclear" and not "forbidden". The app itself still chooses only bus stops there.

**Tests.** 7 with a real database, and 1 in the browser. The browser test uses fixed answers for the map, because finding a real point on the map in a test is not stable.

## Proof

Integration tests: 64 before, 79 after. Browser tests: 9 before, 12 after. [CI run](https://github.com/enessyasar5-ui/atla-app/actions/runs/51138897197).

## What is still open

- There was no admin page at first. It came [later the same day](2026-12-22-admin-page.md).
- Only the place to get in can be chosen, not the place to get out.
- A confirmed warning is not a guarantee. On Altınyol a wrong choice can be dangerous, so I want to watch how people use it.

**Which part of the product does this help?** The first one makes the pilot with a company possible. The second one is about the question "do people feel safe?".
