# Why I delete code and don't repair it

23 December 2026. State: draft.

One file in Atla had 2,403 lines. Routes, requests, stops and trips were all inside. When I changed one thing, I was afraid for the others. So I fixed small things around the problem and never the problem.

Now I have another rule: **if a part doesn't work, I delete it and write it again.**

## What I need for this

It only works when a part is really separate. So the server is now 26 parts, and every part has four things:

- **a door:** the others can use only this door, never the inside,
- **its own tables,**
- **tests from the outside:** they ask the app like a phone does, and they don't care how the inside looks,
- **a page:** what is it for, how should it work, and when should I *not* delete it.

A test checks the doors. If I use the inside of another part by mistake, the build is red.

## Does it work?

I did it with the part that decides where a car can stop. I deleted it and wrote it again. Then I compared the old and the new one on 25 real routes in İzmir, 481 parts of road. 424 answers were the same, 57 were stricter, and none was less strict. The 57 were roads that Google doesn't name. The old code said "a car can stop here", also at the exit of a fast road. [The numbers are here](log/2026-12-22-transport-modules.md).

## The dangerous part

Sometimes the code is right and the *rule* is wrong. One example: the same two people shouldn't ride together all the time. The code did this perfectly. But two colleagues who go to work together every day would be separated after three days, and the passenger would have no ride at all.

If I had deleted the code, I would have written the same mistake again. So every page now has a list "don't delete when", and the first question is always: is the code wrong, or what I asked for?

## What it costs

- It took days, and users see almost nothing of it.
- The tests must be good. They are the only thing that stays.
- Not every screen is there yet. The ride screen was one file with more than 3,000 lines, and now it has parts too. The event and profile pages are still in one piece.
