---
title: An entry is read when its end has been on screen; readAtMillis means first opened
author: Mikkel
date: 2026-12-25
branch: fix/229-230-coming-back
cost: { minutes: 24, tokens: 487208 }
id: l-206e36ee
scope: repo
status: active
---

## Decided
- `EntryProgress.readAtMillis` in `UserState.kt` keeps meaning "first opened", because `metVoices`, Who's who, author names, `Arrivals` and `ScheduleKey` all rest on it: a person has been met as soon as the entry is opened (#229).
- Finished is stored the other way round, as `unfinished`, because its default (false) keeps every entry read before this change read. A `finished` flag would have made existing readers' whole history unread.
- The unread dot, `tonightCard`, `firstUnreadId` and `unreadCount` go by `isRead`, not `readAtMillis`.
- `openingPosition` in `Timeline.kt` opens at the newest entry when nothing is unread, because the top is 3 May, months behind a caught-up reader (#230).
## Tried and ruled out
- Finishing on any laid-out page in `ReaderScreen.kt` `Body`: neighbour pages are composed while the pager is dragged, so a short telegram only peeked at would count as read. Only the current page is watched, and only once `placed`.
## Watch out
- In `ReaderFinishTest`, a full-height `swipeUp()` starts on the bottom bar and scrolls nothing, so swipe within the text instead.
