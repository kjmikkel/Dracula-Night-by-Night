---
title: "A character's name depends on the entry it is shown for: Mina is Mina Murray before 24 August"
author: Mikkel
date: 2026-12-24
branch: fix/mina-murray-before-the-wedding
cost: { minutes: 1, tokens: 3843 }
id: l-51233b7b
scope: repo
status: active
touches:
  - data/characters.yaml
  - data/whos_who.yaml
---

## Decided
- `data/characters.yaml` has `earlier: {name, until}` for Mina; `Story.authorOf` / `recipientOf` (content/Story.kt) pick the name from the entry's place in the story, because the one fixed name in characters.json gave away the wedding of 24 August from 9 May on and contradicted the headings of nine entries.
- The name follows the entry, not everything that has been read (as WhosWhoView does), because a letter headed "Mina Murray" should still say so after the wedding, and someone reading freely in October should see the name its heading uses.
- The entry that tells of the change (1893-08-24-mina_harker-01) uses the earlier name wherever it is unread (rows, Next card, Tonight, notifications), because the Next card shows it days ahead. ReaderScreen gets the later name (read = true in readerFor), since the open heading already has it.
- `Story.nameOf(id)` was removed so that no screen can name an author without saying which entry it is for.
## Tried and ruled out
- Reusing the names in data/whos_who.yaml: they differ for other voices, and the Demeter captain's first one is "The dead man at the wheel", which would give away his fate on his own log.
## Watch out
- `earlier` covers one change per person and only Mina uses it; Arthur's title (Lord Godalming) in characters.yaml is left out because it gives nothing away.
