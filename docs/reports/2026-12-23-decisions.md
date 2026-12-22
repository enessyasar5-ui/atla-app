# People hear about decisions, and decisions are recorded

23 December 2026. State: draft.

**Problem.** The admin page could approve a driver or close a complaint, but nobody was told. And with more than one admin, I couldn't see who decided what. While I worked on this I saw a third problem: a driver with bad ratings goes back to "waiting for review", but in the list they looked like a new application.

**What it does.**

- **News in the profile.** The person sees the decision there, and also as a push message if that is turned on. The texts are fixed, so an admin can't send free text by mistake.
- **A list of decisions.** It shows who decided, what and when. The decision and its record are saved together. The code has no way to change or delete a record.
- **Why a driver waits.** The admin sees the reason, for example the average rating, or that an earlier application was declined. The driver doesn't see this.

**What stays private.** Only the person who complained hears that the complaint was checked. The other person hears nothing, and the note of the admin is never shown outside. Invite codes are not written into the list of decisions.

**Proof.** 4 new integration tests, and the browser test of the admin page now goes further: the employee who was removed sees the news and closes it. [CI run](https://github.com/enessyasar5-ui/atla-app/actions/runs/51167063147): 103 integration tests and 14 browser tests pass.

**What is still open.**

- A driver who was approved again after bad ratings can go back to review with the next rating, because the average is still low. The rule needs a fresh start after a review. That is a product decision.
- The push text is always Turkish.
- Who can open the database can still change a record.

**Which part of the product does this help?** The question "do people feel safe?". Somebody who reports a problem should hear that it was read.
