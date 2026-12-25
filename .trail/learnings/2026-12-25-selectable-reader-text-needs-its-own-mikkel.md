---
title: Selectable reader text needs its own focus and double-tap rules
author: Mikkel
date: 2026-12-25
branch: feat/open-issues
cost: { minutes: 38, tokens: 735397 }
id: l-dd9aa44b
scope: repo
status: active
touches:
  - app/app/src/main/java/com/jensen/draculanightbynight/domain/Arrivals.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/reader/Reader.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/reader/ReaderScreen.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/reader/ReaderViewModel.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/timeline/Timeline.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/timeline/TimelineScreen.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/timeline/Tonight.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/user/UserRepository.kt
  - app/app/src/main/java/com/jensen/draculanightbynight/user/UserState.kt
  - app/app/src/test/java/com/jensen/draculanightbynight/a11y/Cases.kt
---

## Decided
- `SelectableText` in `reader/ReaderScreen.kt` wraps the reader's `LazyColumn` in a `SelectionContainer` whose focus is allowed only while pressed (`focusProperties { canFocus = pressed || focused }`), because the container is a plain `focusTarget` with no `Focused` semantics: Tab stopped on it invisibly before the text (#114), and tests can't see it.
- `doubleTapTimeoutMillis = 0` there, because Compose takes two quick swipes from the same spot for a double tap and selects a word (`ReaderSelectionTest` proves it).
- A search result (`search/Search.kt`) carries block and permille, not only the block, because paragraphs run to 4,700 characters, several screens; `ReaderViewModel.onPlaced` clears the request so rotation doesn't jump back to it.
- `EntryProgress.finishedAtMillis` is separate from `readAtMillis`, because who's who (#236) needs when an entry was finished to mark lines new, and `readAtMillis` is when it was opened.
## Tried and ruled out
- Making the container itself the only focus stop and dropping `focusable()` from the list: it exposes no focus semantics, so focus can't be requested or shown.
- Saving a search hit through `UserRepository.savePosition` before opening the reader: in the split view the reader's state is stale for a moment and scrolls back to the old place.
- Dropping only the 120 dp cap on the reader's follow switch at large text (#223): between the arrows even "Telegrams" is cut off, so the switch has its own line.
## Watch out
- Robolectric crashes in `android.widget.Magnifier` on a long press (`Surface.destroy`); shadow it as `ReaderSelectionTest.NoMagnifier` does.
- An `OutlinedTextField` label is struck through by `focusRings()`; use a filled `TextField` (`SearchScreen.kt`).
