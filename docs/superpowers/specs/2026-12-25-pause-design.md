# Dracula Night by Night — Pause the story

**Status:** Approved by the owner, implemented · **Date:** 2026-12-25
**Builds on:** [App design](2026-10-14-app-design.md), [plan A](2026-10-15-app-plan-a-design.md) (skip ahead,
notifications), [Carry on from here](2026-10-16-app-plan-c-design.md) (#231)
**Replaces:** "There is no pause for a holiday" in plan C's Carry on section

## Intent

Two readers need the story to stop for a while:

- **Overwhelmed:** too much is waiting. They want nothing new until they have caught up.
- **Busy:** for some time, notifications popping up would be inconvenient. They may not know for how long.

"Carry on from here" helps only afterwards: until then entries pile up and are announced, and carrying on locks some
that had arrived.

## Goals

- One tap stops the story: nothing new arrives and nothing is announced until the reader resumes.
- What had arrived stays readable, during the pause and after it.
- Resuming moves the rest of the story on by the length of the pause.

## Non-goals

- A return date, or resuming by itself.
- Pausing On the actual days (its dates are the real ones; the notification switch is there) or in Read freely.
- A reminder that the story is paused. It would be the message the busy reader asked not to get.

## Anti-goals (a failure even if it works)

- An unread entry that had arrived locks because of a pause.
- A notification about an entry during a pause, or a burst of them on resuming.
- The app shows an arrival date for an entry while the story is held. The date would simply pass.

## Approaches

| | What it does | Trade-off |
|---|---|---|
| **Hold the story** (chosen by the owner) | The schedule stands still until Resume | Serves both readers; a new state that the timeline, notifications and Settings must respect |
| Only silence it | Notifications stop, entries keep arriving | Least work, but the overwhelmed reader's pile keeps growing |
| Push the story back | The start date moves by a chosen number of days | Nothing to forget, but needs a guess at the length and locks entries that had arrived |

## What the reader sees

**Next card**, where the app says what is coming. In the same tempo it gets a second button:

```
Next                              Next
Mina Harker · Journal             Mina Harker · Journal
Saturday 26 December, 10:00       Paused: arrives after you resume
[Read it now]  [Pause the story]  [Read it now]  [Resume]
```

**A line above the list** while paused, like "Reading 2 days ahead · Back to real time":

```
Paused since 12 October                          Resume
```

**Settings**, under Start date: "Pause the story · Nothing new arrives until you resume", and while paused "Resume the
story · Paused since 12 October".

**Bookmarks and a locked entry in the reader** say "Arrives after you resume" instead of a date.

Pausing and resuming ask for no confirmation: neither locks or loses anything.

## Rules

1. A pause remembers the moment it began and the time zone. Until Resume, the schedule behaves as if it were still that
   moment there, wherever the reader travels and whatever the phone's clock says.
2. **Resume** moves the start date on by the number of whole days (24 hours by the clock on the wall) since then. So
   nothing locks, entries keep their time of day, and at most a day's entries are there at once. Paused 12 October
   20:00 and resumed 19 October 08:00, the story continues from 13 October 08:00. With a head start, the days are counted
   from the point the reader had reached, so a clock change in between can't lock anything. After a pause shorter than a
   day the start date stays, and what was held back is there at once. Resuming further west before the clock there has
   passed the time of the pause can lock the last hours' entries until it has, as the same journey does without a pause.
3. Entries that arrive because of resuming are not announced, like those of every other change to the schedule.
4. **Reading ahead still works while paused** ("Read it now", "Skip to a day", a locked bookmark), counted from the held
   moment. So a paused reader can take the entries one at a time. The head start is kept on resuming.
5. "Carry on from here" is not offered while paused. After resuming it is, if three days or more are still waiting.
6. Changing the mode or the start date and Start over end the pause. Choosing the mode or the
   start date already in use does not.
7. Pause is offered only while something is still to arrive. Resume is there for as long as the story is paused.
8. The pause is part of a backup. Loading one made during a pause gives a paused story, and the line above the list says
   so.
9. A second tap within half a second of pausing or resuming is ignored: Resume takes Pause's place, so a double tap would
   undo itself.

## Owner's decisions

- The two uses above, and holding the story rather than silencing it or pushing it back (2026-12-25).

## Proposed by the builder, approved with the design

- No confirmation, no return date, no reminder.
- Pause sits on the Next card and in Settings, not on the Tonight card, which already has Read and Carry on.
- Reading ahead stays possible during a pause (rule 4).
- Whole days on resuming, so times of day are kept (rule 2).

## Added after approval, from the final review

- The pause keeps its time zone (rule 1), so a journey neither locks entries nor lets new ones in.
- Choosing the start date already in use keeps the pause (rule 6).
- A double tap doesn't undo itself (rule 9).

## How it fits the code

- **Saved state:** `UserState.pausedAt` (epoch milliseconds) and `pausedZone` (a zone id), null by default, so older files
  load unchanged. `withMode` clears them, which covers rule 6 apart from Start over in Read freely, where there is no pause.
- **Schedule:** `ReadingSettings` carries the held moment and zone. `UnlockSchedule.isUnlocked`, `Arrivals` and
  `SkipAhead` use them instead of now and the current zone. That covers the timeline, reader, search and bookmarks, which all go
  through `isReadable`.
- **Dates:** `Arrivals.arrivesAt` cannot return null for a held entry: null already means "always readable", and the
  timeline would take the story for finished. The screens get a separate `paused` and choose their wording by it.
- **Notifications:** `nextWake` returns null and `planNotifications` posts nothing while paused. `ScheduleKey` includes
  the pause, so that pausing cancels the alarm and resuming sets it.
- **Repository:** `pause()` and `resume()`, each one store update that moves the notification baseline to now. They also
  ignore the second tap (rule 9), so the timeline and Settings share the guard.
- **`catchUp`** returns null while paused.

## Testing

- **Schedule:** nothing arrives while held; the examples in rule 2, a pause under a day, a clock set back, a change to
  winter time, a journey east and west; no unread entry that had arrived ever locks, tried for many pause and resume times over the real story.
- **Notifications:** no wake and no post while paused; nothing announced on resuming; the next arrival is.
- **State:** older files, backups, and what ends a pause (rule 6).
- **Screens:** pausing and resuming from the timeline and from Settings; no arrival date anywhere while paused.
- **Accessibility:** ratchet cases for the paused timeline, Bookmarks and Settings.
- **By hand:** pause, travel a week ahead in a debug build, check that no notification came, and resume.

## Left to the builder

- Exact wording and spacing, and how the Next card's buttons wrap at large text.
- Names in the code.
- Updating plan C's Carry on section and the "catching up" row of `docs/audiences.md`.
