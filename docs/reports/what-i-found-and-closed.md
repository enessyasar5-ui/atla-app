# What I found and closed

24 December 2026. State: draft.

In December I stopped adding features and tried to break my own app, together with an AI assistant. It was worse than I thought. There are no real users yet, so no real person was affected. These are the most important things.

| What was wrong | What could happen | Now |
|---|---|---|
| Every new user was in the demo company | Everybody could ride for free | You need a code from your company |
| The home of a driver was in the stop list and in the search | Any user could see where a driver lives | Only an area, until the driver says yes |
| "Delete my account" left the licence, the plate and the home address | We kept data after we promised to delete it | The name, the documents and the places are gone. A test looks into every table. Only complaints stay, and a lawyer must say for how long |
| 40 passwords at the same moment were all checked, the limit is 10 | It was easier to guess a password | The try counts before the check |
| The payment message was always believed | A wrong amount could still open a place | Only the right signature and the right amount, and only once |
| Some Android phones refuse a notification from a web page | When a new request came, the screen of the driver could go empty. I saw this only in a test, not on a real phone | The screen stays, with or without the notification |
| After a reload the app used two addresses from the code | You searched for a ride between two places that weren't yours | The app asks for your home and work, and never makes up a place |
| The app said "your money comes back" | Nobody sent any money | It says that the refund is waiting |

## How I know that they are closed

I didn't only read the code. For most of these I first wrote a test that shows the problem on the old code. It had to be red. Then I fixed the code, and the same test had to be green.

One example is the driver's home. [Five tests were red](https://github.com/enessyasar5-ui/atla-app/actions/runs/51299201897), and after the change [they are green](https://github.com/enessyasar5-ui/atla-app/actions/runs/51300068929).

Today 142 tests run against the real app with a real database, on every change. Four security scans run too.

## What I learned

- **A leak can hide in a small number.** It is not enough to hide the home address. If the app says how many metres the car drives to the pickup, you can use this number and the line on the map to find the house. So I had to think like the person who is looking for it.
- **One closed door is not enough.** The same home was also visible with the live position, with the shared link and with the number of the stop.
- **A test can sleep.** One test said "the driver never gets the passenger's code". It was green, but the ride in this test had no code at all. So now I break the app on purpose, about 60 times in different places, and look if a test turns red. Three guards slept, and I woke them up.
- **All small tests can be green while the app doesn't start.** It happened to me. Now the whole app starts in every check.

## What is still open

- Nobody from outside has tested the security. I would like this before the real start.
- You can't reset a forgotten password yet.
- One person can still make many accounts.
