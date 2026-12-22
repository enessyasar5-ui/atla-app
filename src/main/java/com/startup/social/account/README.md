# account

Who somebody is: registration, sign-in and the user row.

- **Contracts:** `Accounts` (who is signed in, lock a person before a change) and `SignIn` (register, log in).
- **Table:** `users`.
- **Needs:** no other module. The others need it.
- **Two plugs for other modules:**
  - `SignUpStep`: something to do when a person registers. Consent and invite codes use it.
  - `PersonalData`: every module that keeps personal data says what it knows and how to delete it. "Download my data" and "Delete my account" find these classes themselves.
- **Rules that must stay:** a new user has no rights and no company. A login attempt counts before the password is checked. An unknown e-mail and a wrong password look the same. Read a person with `lock` before you change the row.
- **To replace it:** delete the classes, keep the four interfaces, and write until `AccountIT`, `AuthenticationSecurityIT` and `SignInServiceTest` are green.
- **Weak:** e-mails are not verified, and a user can't change or reset a password yet. Registration tells you if an e-mail is in use.
