---
title: DataStore 1.3.0 closes the read-during-save gap; 1.2.1 strands a new reader even without a missing file
author: Mikkel
date: 2026-12-25
branch: claude/confident-heyrovsky-a9b9a9
cost: { minutes: 24, tokens: 53781 }
id: l-5032e2be
scope: repo
status: active
touches:
  - app/gradle/libs.versions.toml
---

## Decided
- Upgraded DataStore 1.2.1 -> 1.3.0 (`app/gradle/libs.versions.toml`): it moves the file atomically, and labels a read made without the lock with the last cached version, so the real state always follows. `ReadDuringSaveTest` guards both.
- `AppContainer` takes its `storage`, only so tests can pass `testStorage(files)` (`RetryingStorage.kt`). Windows refuses an atomic replace while anything has the file open: 14 of 1,500 `ReaderPlaceTest` openings failed with "Unable to rename", 0 of 3,000 with the retry. Android and Linux never refuse, so the app has no retry.
- No recovery from `user_state.json.tmp`: after an atomic move a killed process always leaves a whole `user_state.json`.
## Tried and ruled out
- ATOMIC_MOVE storage on 1.2.1: half a fix. 1.2.1 raises the version before writing, so a collector that starts anywhere in a save keeps the old state until the next save.
- One shared collector: it makes one such read itself, and then every screen is stuck at once.
## Watch out
- A plain JUnit test has SDK_INT 0, so DataStore uses `File.renameTo`: test the swap under Robolectric.
- Waits on a save made after `markOpened` need `compose.waitForIdle()` inside them (`ReaderPlaceTest`, as `ReaderFinishTest`).
