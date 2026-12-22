# 2. Every module can be deleted and written again

22 December 2026. State: accepted.

**Problem.** Old code gets one patch on top of another, until nobody wants to touch it.

**Choice.** If a module doesn't work, I don't patch it. I delete the inside and write it again. For this every module needs:

- one interface, the contract,
- tests that check only the contract, not the classes inside,
- its own tables,
- a half-page README: what it does, what it needs, how to replace it, what is weak.

Before I delete something:

1. I write down in one sentence why it broke.
2. I add a test that finds the mistake.
3. If the contract is wrong, I change the contract first.

User data, tests and the git history are never part of the delete. Small things, like a version number or a typo, are just fixed.

**Other option.** Normal fixes only. That is faster for one bug, and slower for the tenth bug in the same place.

**Cost.** The tests must be good, because they are the only thing that survives. If two new versions of a module fail as well, the border of the module is probably wrong.
