# Features: where they are, and when to delete them

For AI assistants and new developers. Find the feature here, then read the `README.md` in its folder. Every page has the same parts: purpose, how it should work, contract, what must stay true, when to delete it, when not to.

Java folders are under `src/main/java/com/startup/social/`, screens under `frontend/src/`.

## First find out what is wrong

Go through this list from the top. Stop at the first "yes".

1. **Is it a setting or a missing key?** Without a Google key routes are straight lines. Without push keys no message arrives. Nothing is broken.
2. **Does the page say that this is how it should work?** Then the code is right, and the *contract* doesn't fit any more. Ask the owner. Change the page and its test first, then the code.
3. **Is it only shown wrong?** The module that shows a value often doesn't own it. Go to the owner of the table.
4. **Is one number, text or road wrong?** Fix this one thing and add a test for it. Don't delete a module for a typo.
5. **Can you write a test that follows the contract and fails?** Now the inside is wrong. If it is one clear mistake, fix it. If you don't understand the code, or it broke before in the same place, delete the inside and write it again.
6. **Did two new versions fail too?** Then the border of the module is wrong. Stop and talk to the owner.

## How to delete and write again

1. Write down in one sentence why it broke.
2. Add the test that fails.
3. Keep the interface, the tables, the tests and the page. Delete the other classes in the folder.
4. Write the new inside until the tests on the page are green. Then run all tests.
5. Update the page if you learned something.

Never delete user data, a Flyway file that is on `main`, a test, or the git history.

## The map

| Feature | Module | Flag | Screen |
|---|---|---|---|
| Ask for a seat, PIN, no-show | `transport/request` | `boarding-pin` | `features/ride-passenger`, `features/ride-driver`, `features/boarding-pin` |
| Find a driver, choose my own stop | `transport/match` | `own-stop` | `features/ride-passenger`, `features/own-stop` |
| Publish a route, hide the driver's home, drive to an event | `transport/offer` | `event-rides` | `features/ride-driver`, `features/event-rides` |
| Start and end a trip | `transport/trip` | | `features/ride-driver` |
| Live position, "the driver left the route" | `transport/live` | `route-deviation` | `features/live-location` |
| Safe places to stop, night rule | `transport/road` | `night-rule` | |
| "This forbidden place is fine" | `transport/objection` | `own-stop` | `features/own-stop` |
| Wait for a driver who passes | `transport/waiting` | | `features/ride-passenger` |
| Block a person, not always the same two | `transport/pairing` | `user-block`, `repeat-limit` | `features/user-block` |
| Stops | `transport/stop` | | |
| Ratings and reports | `feature/rating` | `trip-rating` | `features/trip-rating` |
| Share the ride, emergency | `feature/safety` | `trip-safety` | `features/trip-safety` |
| "A car can't stop here" | `feature/hazard` | `stop-hazards` | `features/stop-hazards` |
| Messages on the phone | `feature/push` | `push` | `features/push`, `public/sw.js` |
| Invite a friend | `feature/referral` | `referral` | `features/referral` |
| Register, log in | `account` | | `pages/auth-page.tsx` |
| Consent, my data, delete my account | `privacy` | | `features/privacy` |
| My profile | `profile` | | `pages/profile-page.tsx` |
| Company and invite codes | `company` | `company-invite` | `features/company-invite` |
| Driver application, points | `driver` | | `features/ride-driver`, `pages/profile-page.tsx` |
| Events, places, cancellation | `event` | | `pages/events-page.tsx`, `pages/event-detail-page.tsx`, `features/reservation-cancel` |
| Subscription | `subscription` | | `pages/profile-page.tsx` |
| Money messages, refunds | `payment` | | |
| Messages about decisions | `notice` | | `features/notices` |
| Who decided what | `audit` | | `features/admin` |
| Demo people and rides | `demo` | | |

The admin page (`/yonetim`, `features/admin`) has no rules of its own. The first admin is made by hand in the database: `update users set role = 'ADMIN' where email = '...'`.

## Parts of the ride screen

These folders have a page of their own, in the same form. They belong to no server module, or to several.

| Folder | What |
|---|---|
| `features/ride-passenger` | The screen of a passenger |
| `features/ride-driver` | The screen of a driver |
| `features/map` | Everything that talks to Google Maps |
| `features/live-location` | The live lines between driver and passengers |
| `features/place-picker` | The window to choose a place |
| `features/commute` | Home and work |

The scenarios in `e2e/screens` say if a new version does the same as the old one.

## Turn a feature off

Set `APP_FEATURES_<NAME>=false`, for example `APP_FEATURES_TRIP_RATING=false`. A flag that isn't in the settings is on. The server answers `404 FEATURE_DISABLED`, and the screen hides the part (`useFeature('<name>')` in `lib/features.ts`). Turn it off first. Delete it later, when nobody misses it.

To remove it completely: delete the module and the screen folder, follow the compiler to the lines that used them, and drop the tables with a new Flyway file.

## What is not separate yet

- `controller/RouteController` and `controller/StopController` serve several modules. They have no rules inside.
- `service/GoogleApiBudget` and `service/GooglePlacesService` have no contract yet.
- `TopicSubscriptionGuard`, `WaitingService` and `ReferralService` still read a table of another module. `ModuleBoundaryTest` has the list, and it can only get shorter.
