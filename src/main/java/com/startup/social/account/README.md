# account

**Purpose.** To know who somebody is. Everything else builds on this.

## How it should work

1. A person registers, accepts the terms and gets no special rights and no company.
2. After the login, the app sends a token with every request.
3. After 10 wrong passwords for one account, the person waits.

## Contract

- **Java:** `Accounts` (who is signed in, lock a person before a change), `SignIn`
- **Plugs for other modules:** `SignUpStep` (do something at the registration), `PersonalData` (say what you know about a person and delete it)
- **HTTP:** `POST /api/auth/register`, `POST /api/auth/login`
- **Table:** `users`
- **Settings:** `APP_JWT_SECRET`, `APP_JWT_EXPIRATION_HOURS`, `APP_LOGIN_...`
- **Errors:** `EMAIL_IN_USE`, `PASSWORD_TOO_LONG`, `TOO_MANY_ATTEMPTS`
- **Needs:** no other module

## Must stay true

- An attempt counts before the password is checked, also with 40 attempts at once: `AccountIT`
- An unknown e-mail and a wrong password look the same: `AuthenticationSecurityIT`
- Nobody becomes an admin with a request: `AuthenticationSecurityIT`
- It uses no other module: `ModuleBoundaryTest`

## Delete and rewrite when

- the login itself changes, for example to a login with the phone number.

## Don't delete when

- "I get 401 everywhere": first check `APP_JWT_SECRET` and the age of the token. The token code is in `security`, not here.
- "The registration fails": a `SignUpStep` of another module can be the reason (`privacy`, `feature/referral`).
- "Many people are blocked at once": they share one IP address. That is a setting.

## Known gaps

- No e-mail check, no password reset, no limit for registrations.
