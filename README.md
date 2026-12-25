# Dracula Night by Night

Bram Stoker's *Dracula* is told in diaries, letters, telegrams and newspaper cuttings, each with its own date. This Android
app delivers them one by one, when they were written: Jonathan Harker's first entry on 3 May, the last on 6 November.

<p>
  <img src="docs/screenshots/timeline.png" width="270" alt="The timeline: a card with the four entries waiting, then the entries of 8 and 9 May with author, reading time and first lines, and the next one to arrive">
  <img src="docs/screenshots/reader.png" width="270" alt="The reader: Jonathan Harker's journal for 8 May, set like a book page">
</p>

## What it does

- **Three ways to read.** *In the same tempo* starts the story on a day you choose and keeps its gaps; *On the actual
  days* follows the calendar from 3 May to 6 November; *Read freely* opens everything at once, in order of date.
- **Tells you when an entry arrives,** if you want it to, and lets you read ahead when you can't wait.
- **A reader made for the documents.** Diaries, letters, telegrams and cuttings each have their own look. Swipe
  between entries, and come back to the line where you stopped.
- **Finds things again.** Bookmarks, search in the entries that have arrived, a filter for voices and kinds of document,
  and a Who's who that grows as you read.
- **Two panes** on tablets and other wide screens: the timeline beside the entry.
- **Fits the reader.** Light, dark and high-contrast themes, four text sizes and four reading fonts, and it's built to
  work with TalkBack, large text and a keyboard.
- **Private and offline.** The whole book is in the app. It has no internet permission, no account and no tracking
  ([privacy policy](docs/privacy.md)). Your reading can be saved to a file and loaded on another phone.

It needs Android 8.0 or later.

## Building the app

You need JDK 21 and the Android SDK (platform 37). The Gradle project is in `app/`, so open that folder in Android Studio,
or run from it:

```sh
cd app
./gradlew :app:installDebug                              # build, and install on a connected phone or emulator
./gradlew :app:testDebugUnitTest :app:lintDebug          # the tests and lint that CI runs
./gradlew -p buildSrc test                               # tests for the release signing settings
```

On Windows, use `gradlew.bat`. The unit tests include an accessibility check of every screen in light, dark, high
contrast and large text. A new problem fails the build; the known ones are listed in
[`a11y-baseline.txt`](app/app/src/test/resources/a11y-baseline.txt).

Debug builds can travel in time, so you don't have to wait for an entry:

```sh
adb shell am broadcast -n com.jensen.draculanightbynight/.debug.TimeTravelReceiver --es at 2027-05-04T21:59:30
```

### Release builds

`./gradlew :app:bundleRelease` builds the bundle for the store, and `:app:assembleRelease` an APK. Without a key they
are unsigned. To sign them, copy [`keystore.properties.example`](app/keystore.properties.example) to
`keystore.properties` in the same folder and fill it in, or set the four `DNBN_*` environment variables it names. Set all
four or none. Git ignores the file and the keystore; never commit either.

## The story data

The app's text comes from `data/`, where a Python pipeline turns the Project Gutenberg edition into dated entries:

| File | What it is |
|---|---|
| `source/` | The Project Gutenberg HTML, with a checksum |
| `characters.yaml` | Who writes and who is written to |
| `overrides.yaml` | Corrections by hand: dates, times and places the text doesn't state |
| `whos_who.yaml` | The Who's who, each line tied to the entry that reveals it |
| `out/*.json` | The result, committed and bundled into the app by the Gradle build |

To rebuild it you need Python 3.12 or later:

```sh
cd data
python -m venv .venv
source .venv/bin/activate                # on Windows: .venv\Scripts\activate
pip install -e ".[dev]"
python -m pipeline build --strict        # writes out/*.json; any warning stops it
python -m pipeline report                # lists the entries without a time
python -m pipeline review                # writes out/review.html and out/whos-who-review.html
pytest -q
ruff check .
```

`out/calendar.html`, written by hand, shows how many entries each day has. It loads `entries.json`, so serve it: run
`python -m http.server -d out` in `data/` and open <http://localhost:8000/calendar.html>.

Open `out/review.html` in a browser to check every entry's date, time and author by eye. Commit `out/*.json` with the
change that caused it: CI builds the data again and fails if the committed files differ.

## Documentation

- [Audiences](docs/audiences.md): who the app is for, and how that settles design questions.
- [Design specs](docs/superpowers/specs) and [implementation plans](docs/superpowers/plans), one per part of the app.
- [Accessibility spike](docs/accessibility-spike.md): what TalkBack, large-text and keyboard readers met in version 1.0.0.
- [UI/UX reviews](docs/ui-ux).

## Licence and source

The code is under the [Apache License 2.0](LICENSE). *Dracula* (1897) is in the public domain in the United States; the
text is [Project Gutenberg eBook #345](https://www.gutenberg.org/ebooks/345), and Project Gutenberg's header and
licence are not included in the app. The bundled fonts have [their own licences](app/app/src/main/assets/licenses).
