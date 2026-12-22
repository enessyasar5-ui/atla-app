# An admin page

22 December 2026. State: draft.

**Problem.** Invite codes, driver applications and messages about stops waited for a decision, but there was no page for them. I could only answer with commands to the server.

**What it does.** The page `/yonetim` shows everything that waits for a decision:

- driver applications: approve or decline,
- complaints: close with a note,
- "this place is not forbidden": open the place or keep it closed,
- "you can't stop here" from drivers: close the place or not,
- companies: make a code, cancel a code, remove a member.

**Who can see it.** Only an admin. The server checks this on every request, so hiding the page is not the protection. Other users don't even download the code of the page. Nobody can become an admin inside the app; this is one change in the database.

**What I left out.** The list of driver applications shows no phone number, e-mail or home address, because the decision doesn't need them.

**Proof.** 3 new integration tests and 2 browser tests. In one of them an admin makes a code, an employee joins with it in a second browser, and then the admin removes the employee. [CI run](https://github.com/enessyasar5-ui/atla-app/actions/runs/51149929663): 95 integration tests and 14 browser tests pass.

**What is still open.**

- Passengers and drivers get no message when an admin decides.
- There is no list of who decided what and when. With more than one admin this is needed.
- Events and venues can't be created on this page yet.

**Which part of the product does this help?** The pilot. With this page I can let a company in and check drivers without a developer.
