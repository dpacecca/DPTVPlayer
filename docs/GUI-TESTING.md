# GUI testing without a device (as of 2026-12-28)

> Purpose: drive the whole app with remote-control keys on the JVM and get screenshots and a focus log.

## What it is

`app/src/gui/java/tv/own/owntv/gui/` boots the real `OwnTVApp` and `MainActivity` under Robolectric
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

The harness joins the build only with `-Pgui`. Without it, its sources are not compiled and its
libraries are not downloaded.

Robolectric's native library sometimes aborts the JVM soon after launch ("JniConstants: Class not found",
exit value 134). That is not the app; `run.py` runs the flow again when it happens.

## Flow files

`tools/gui-test/flows/*.flow`, one command per line. The command list is in `gui/Flow.kt`
(`down*3`, `hold ok`, `wait 2000`, `expect text`, `focus text`, `shot name`, `unseeded`, ...).

## What it cannot show

- Video. Streams are never answered, so the picture stays black; playback needs a device.
- Speed, frame drops and animation smoothness. Slide animations jump to their end.
- The on-screen keyboard and vendor firmware behaviour.
- The simulator differs from a TV in ways that can look like app bugs. Three were found and are
  handled in the harness (touch mode, frames only drawn on demand, date skeletons). Confirm a new
  finding in the code, or on a device, before treating it as a bug.

Sports and channel logos use the network (ESPN, logo hosts), so those screens change from day to day.

## First walkthrough (2026-12-28)

Eleven findings, fixed in v2.15.2; the `CHANGELOG.md` section lists them. A video box left over the
categories at start-up was also reported from a TV. It did not reproduce here, where slides jump to their
end; the guide now re-reads the box's position after every move.
