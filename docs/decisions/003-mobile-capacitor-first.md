# 3. Mobile: Capacitor first, Kotlin later

22 December 2026. State: accepted.

**Problem.** Atla must be in the App Store and in Google Play. There is one web app in React and no Mac yet.

**Choice.** First I put the React app into a mobile shell with Capacitor. Later the screens can be written in Kotlin (Kotlin Multiplatform), when the app has users and needs it.

To keep that step cheap:
- rules live in the backend, the screens only show the result,
- the API is described in a file, so a Kotlin client can use the same one,
- location, notifications and maps are behind one interface in the frontend,
- both versions use the same app ID and the same signing key.

**Other options.**
- *Kotlin from the start:* better for the phone, but every screen must be written first, and the pilot waits.
- *Only the web:* no store, and weaker location and notifications.

**Cost.** The screens will be written twice. Apple also refuses apps that are only a website in a box, so the app needs real phone features.
