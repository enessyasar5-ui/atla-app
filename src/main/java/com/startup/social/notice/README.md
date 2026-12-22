# notice

A message of the app to one person, for example "your application was approved".

- **Contract:** `Notices`. Every message has a fixed kind, so nobody can send free text.
- **Table:** `user_notices`.
- **Needs:** push messages. If push doesn't work, the message is still in the profile.
- **Rules that must stay:** a complaint is private. Only the person who complained gets a message, never the other one.
- **To replace it:** delete the classes, keep `Notices`, and write until `DecisionIT` is green.
- **Weak:** the text on the phone is always Turkish.
