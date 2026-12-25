---
title: DataStore 1.2.1 hands a screen the defaults if it starts reading while a save is being swapped in
author: Mikkel
date: 2026-12-25
branch: feat/open-issues
cost: { minutes: 24, tokens: 220654 }
id: l-d78cc4f1
scope: repo
status: active
---

## Decided
- `testApp(saved)` in `a11y/Harness.kt` waits until `Notifier.reschedule` has saved the baseline, because a screen opening during that write timed out about 1 time in 360 (`welcome-lost-save` in `RatchetTest`). A heap dump showed the Welcome screen holding `UserStateSerializer.defaultValue` at the same version as the right state, so nothing newer ever corrected it.
- `ReaderFinishTest` calls `compose.waitForIdle()` inside its waits, because `ReaderViewModel.markOpened` starts on the main thread and DataStore runs an update's lambda on the caller's dispatcher. Without it 14 of 100 runs timed out; with it none of 100.
## Tried and ruled out
- Slowness: 734 openings under heavy load took at most 0.6 s.
- The damaged file being held open by another program on Windows: the screen still opened.
- "Android swaps files atomically": DataStore's `Api26Impl.move` uses `Files.move(REPLACE_EXISTING)` without ATOMIC_MOVE, and Android's `UnixCopyFile.move` unlinks the target before renaming. The gap is there on phones too, not only on Windows.
## Watch out
- Never `runBlocking` a store write in a test while a reader is showing: it waits behind `markOpened`, which waits for the blocked main thread, and the whole suite hangs. Launch it on `app.scope`.
