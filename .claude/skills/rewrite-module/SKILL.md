---
name: rewrite-module
description: Delete the inside of one module of Atla! and write it again from its page and its tests. Use it when a module is broken and nobody understands why, when it broke before in the same place, or when the owner asks for "sil yaz" of a module.
argument-hint: "[module, for example pairing or place-picker]"
---

# Rewrite one module: $ARGUMENTS

Work on one module only. Stop and ask the owner when a step says so.

1. **Read the page.** `docs/features/README.md` finds the folder, its `README.md` is the page. Go through "First find out what is wrong". If "Don't delete when" fits, stop and say so.
2. **Is the contract right?** If the page asks for the wrong thing, a new version would do the same wrong thing. Stop and ask the owner.
3. **Write one sentence:** why did it break?
4. **Red test first.** Write the test that shows the mistake: `src/test` for the server, a scenario in `e2e/screens` for a screen. See it red. Use only what is visible from outside, never a class or function inside.
5. **Can the old tests see a mistake?** Look for the rules of this module in `scripts/break-server.mjs` or `e2e/screens/break.mjs`. A rule that no break covers may get lost now. Add the break first.
6. **Delete the inside.** Keep: the interface or `index.ts`, the tables, the tests, the page. Delete the other files of the folder. Don't read them again while you write. If you need something that isn't on the page, the page has a hole: write the fact down, it goes on the page in step 9.
7. **Write it again** until the tests of the page are green. Files under 400 lines, cut by what they own.
8. **Compare.** All tests, then for a screen `node screens/compare.mjs origin/main`: only what you wanted to change may be on the list. Then the breaks of this module.
9. **Page.** Add what step 6 was missing. Take away what isn't true any more.
10. **Pull request:** the sentence from step 3, what is different now, and what the page was missing.

If two new versions fail in the same place, the border of the module is wrong. Stop and talk to the owner.

Never delete: user data, a Flyway file that is on `main`, a test, the git history.
