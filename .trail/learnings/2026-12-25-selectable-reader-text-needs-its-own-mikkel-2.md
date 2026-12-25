---
title: Selectable reader text needs its own focus and double-tap rules
author: Mikkel
date: 2026-12-25
branch: feat/open-issues
cost: { minutes: 1, tokens: 6500 }
id: l-a9634d41
scope: repo
status: active
replaces: l-dd9aa44b
---

## Decided
- `SelectableText` in `reader/ReaderScreen.kt` lets its `SelectionContainer` take focus only while pressed, because the container is a focus stop with no `Focused` semantics: Tab stopped on it invisibly before the text (#114).
- `doubleTapTimeoutMillis = 0` there, because Compose takes two quick swipes from the same spot for a double tap and selects a word (`ReaderSelectionTest` shows it).
- A search result (`search/Search.kt`) carries block and permille, because paragraphs run to 4,700 characters, several screens.
## Tried and ruled out
- Making the container the only focus stop, without `focusable()` on the list: it has no focus semantics, so focus can't be requested or shown.
- Dropping only the 120 dp cap on the reader's follow switch at large text (#223): between the arrows even "Telegrams" is cut off.
- From reading the code, not tried: opening a search result through `UserRepository.savePosition`. In the split view the reader may still hold its old state and scroll back there.
## Watch out
- Robolectric crashes in `android.widget.Magnifier` on a long press; shadow it as `ReaderSelectionTest.NoMagnifier` does.
- `focusRings()` strikes through an `OutlinedTextField` label; use a filled `TextField` (`SearchScreen.kt`).
