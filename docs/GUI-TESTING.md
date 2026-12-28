# GUI testing without a device (as of 2026-12-28)

> Purpose: drive the whole app with remote-control keys on the JVM and get screenshots and a focus log.

## What it is

`app/src/test/java/tv/own/owntv/gui/` boots the real `OwnTVApp` and `MainActivity` under Robolectric
(real Koin, Room, sync code and Compose UI) on a 1920x1080 TV screen. A profile, the playlist and the
guide are imported by the app's own code from a server on loopback. No emulator or device is needed.

## Run

```
python tools/gui-test/run.py               # every flow
python tools/gui-test/run.py guide         # one flow
```

Real channels instead of the generated set (files stay local, git ignores them):

```
python tools/gui-test/fetch_fixtures.py https://raw.githubusercontent.com/BuddyChewChew/pluto/refs/heads/main/pluto_us.m3u https://raw.githubusercontent.com/matthuisman/i.mjh.nz/master/PlutoTV/us.xml.gz
```

Output per flow, in `app/build/gui/<flow>/`: numbered screenshots and `log.txt` with the focused
element after every key, and the texts cut off with "…" at each screenshot.

If Maven Central refuses the Robolectric Android jar, set
`GUI_GRADLE_ARGS=-Pgui.robolectricRepo=https://maven-central.storage-download.googleapis.com/maven2`.

The normal unit-test tasks leave these tests out; they run only with `-Pgui`.

Two flows fail today, each on an open finding below: `guide` (2) and `profile-switch` (11).

One run in about a dozen ended right after launch with no failure message and passed on rerun;
the cause is not known.

## Flow files

`tools/gui-test/flows/*.flow`, one command per line. The command list is in `gui/Flow.kt`
(`down*3`, `hold ok`, `wait 2000`, `expect text`, `focus text`, `shot name`, `unseeded`, ...).

## What it cannot show

- Video. Streams are never answered, so the picture stays black; playback needs a device.
- Speed, frame drops and animation smoothness.
- The on-screen keyboard and vendor firmware behaviour.
- The simulator differs from a TV in ways that can look like app bugs. Three were found and are
  handled in the harness (touch mode, frames only drawn on demand, date skeletons). Confirm a new
  finding in the code, or on a device, before treating it as a bug.

Sports and channel logos use the network (ESPN, logo hosts), so those screens change from day to day.

## Open findings (2026-12-28)

| # | Finding | Where |
|---|---|---|
| 1 | With categories or the menu open, the programme title shrinks to "C…": 380 px are reserved for the clock in a box about that wide. | `EpgScreen.kt` `CLOCK_CLEARANCE` |
| 2 | The hidden categories panel shows at the left edge of the guide (counts and "Live TV" behind the menu icons). | `EpgScreen.kt` categories panel offset |
| 3 | NHL table has no W column and shows DIFF twice: only ESPN's first 8 stats are drawn, W is 12th. | `SportsParts.kt` `TableColumns` |
| 4 | "Scripps News" offered for an NHL game: one word of 4+ letters from the broadcaster name scores a match. | `SportsMatcher.kt` `BroadcastWordScore` |
| 5 | Preferred sport-channel language defaults to German on an English device. | `SportsPrefs.kt` `DefaultLanguageNames` |
| 6 | "Latest results" is a row of "TBD v TBD" tennis cards. | Sports hub |
| 7 | The "OK Match page / Hold OK Follow" hint draws over the cards. | Sports hub |
| 8 | Movies, Series and Downloads are in the menu for a live-only playlist (`ARCHITECTURE.md` says they are not). | `NavVisibility` default is STATIC |
| 9 | Every startup shows "Checking…" then "You're on the latest version" over the clock and title. | `UpdateStatusToast.kt` |
| 10 | OK on a menu entry opens the screen but leaves focus in the menu; a second key (right) is needed. | Shell rail |
| 11 | "Who's watching?" opened from the menu has nothing focused (`profile-switch.flow`; confirm on a TV). | `ProfileGate.kt` |
