---
title: "A save that can't be read must not overwrite the kept backup copy (UserState.saveLost)"
author: Mikkel
date: 2026-12-24
branch: fix/keep-backup-after-corrupt-save
cost: { minutes: 4, tokens: 35151 }
id: l-db3e8437
scope: repo
status: active
---

## Decided
- AppContainer's corruption handler returns `UserState(saveLost = true)`, and the collector in `user/Backups.kt` skips such states, because a plain `UserState()` looked like any other change and replaced the kept copy with an empty one five seconds after launch.
- The mark lives in the state, not in the "backup_copy" prefs, because DataStore then stores it together with the empty state: there is no moment when one is saved without the other, and it survives restarts.
- `restored` (Load from a file) and `Backups.keepCopy` clear the mark, because both are the reader saying which reading counts. Start over doesn't clear it, since it says nothing about the old file.
## Tried and ruled out
- Skipping only empty or not-yet-onboarded states: the reader lands on Welcome after the loss, so Begin makes the state look real and the copy is overwritten before they can reach Load in Settings.
## Watch out
- `keepCopy` stores the new target before it calls `acceptLostSave`; the other way round, the collector could write the new state into the old file.
