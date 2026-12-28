---
title: "Backups: the kept copy's writes take turns under a Mutex, and stopCopy waits for the one under way"
author: Mikkel
date: 2026-12-25
branch: fix/stop-copy-race
cost: { minutes: 90, tokens: 721953 }
id: l-4b4cf906
scope: repo
status: active
touches:
  - app/app/src/main/java/com/jensen/draculanightbynight/bookmarks/Bookmarks.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/bookmarks/BookmarksScreen.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/domain/Arrivals.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/domain/CatchUp.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/domain/Pause.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/domain/SkipAhead.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/domain/UnlockSchedule.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/domain/WakeTime.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/notify/NotificationPlan.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/notify/ScheduleKey.kt
---

## Decided
- `user/Backups.kt`: a `Mutex` (`writing`) is held while the kept file is written or changed, by `keepCopy`, the collector in `init` and `stopCopy`. The earlier `synchronized(lock)` covered only the prefs and `_target`, so `keepCopy` and the collector could still write the same file at once.
- `stopCopy` is now suspending, which goes against the earlier decision to keep it non-suspending: it clears `_target` at once, then waits, because it used to return and release the URI permission while a write was still going on.
- It releases the permission only if the same file has not been chosen again meanwhile, and does so in `NonCancellable`, because leaving Settings cancels `viewModelScope`.
## Tried and ruled out
- Reproducing the CI failure of `BackupsTest.stoppingLeavesTheFileAndWritesNoMore` by looping it 600 times on Windows: 0 failures on the old code too. The window is too short there, so passing loops prove nothing.
## Watch out
- `BackupsWritingTest` shows the overlap every time by holding a write open through Robolectric's `registerOutputStreamSupplier`. Use that rather than sleeps for races around the file.
