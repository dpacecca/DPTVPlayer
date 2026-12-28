#!/usr/bin/env python3
"""Run GUI flows against the app, one Gradle run each (the app keeps process-wide singletons).

    python tools/gui-test/run.py                 # every flow
    python tools/gui-test/run.py guide menu-screens

Uses tools/gui-test/fixtures/ when fetch_fixtures.py has filled it, else a generated playlist.
Extra Gradle arguments can be given in the GUI_GRADLE_ARGS environment variable.
"""
import os
import pathlib
import shlex
import subprocess
import sys

HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parent.parent
ATTEMPTS = 3


def main():
    names = sys.argv[1:] or sorted(p.stem for p in (HERE / "flows").glob("*.flow"))
    gradle = str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))
    failed = []
    for name in names:
        command = [
            gradle, ":app:testX86_64DebugUnitTest", "-Pgui",
            f"-Pgui.flow=tools/gui-test/flows/{name}.flow", "--console=plain", "-q",
        ]
        if (HERE / "fixtures" / "playlist.m3u").is_file():
            command.append("-Pgui.fixtures=tools/gui-test/fixtures")
        command += shlex.split(os.environ.get("GUI_GRADLE_ARGS", ""))
        print(f"== {name}", flush=True)
        for attempt in range(1, ATTEMPTS + 1):
            run = subprocess.run(command, cwd=ROOT, capture_output=True, text=True, errors="replace")
            output = run.stdout + run.stderr
            print(output, end="", flush=True)
            # 134: Robolectric's native library aborted the JVM, which says nothing about the app.
            if run.returncode == 0 or "exit value 134" not in output:
                break
            print(f"   the test JVM aborted (attempt {attempt} of {ATTEMPTS})", flush=True)
        ok = run.returncode == 0
        print(f"   {'passed' if ok else 'FAILED'}: app/build/gui/{name}/", flush=True)
        if not ok:
            failed.append(name)
    if failed:
        sys.exit("Failed: " + ", ".join(failed))


if __name__ == "__main__":
    main()
