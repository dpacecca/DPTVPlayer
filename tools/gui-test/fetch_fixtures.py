#!/usr/bin/env python3
"""Download a real playlist and its XMLTV guide for the GUI flows.

    python tools/gui-test/fetch_fixtures.py <playlist-url> [<guide-url>]

Without a guide URL the playlist's own url-tvg is used. The files go to tools/gui-test/fixtures/,
which git ignores: playlists can carry tokens or logins.
"""
import gzip
import pathlib
import re
import sys
import urllib.request

OUT = pathlib.Path(__file__).resolve().parent / "fixtures"


def fetch(url):
    request = urllib.request.Request(url, headers={"User-Agent": "gui-test"})
    with urllib.request.urlopen(request, timeout=120) as response:
        return response.read()


def main():
    if len(sys.argv) not in (2, 3):
        sys.exit(__doc__)
    playlist = fetch(sys.argv[1])
    if len(sys.argv) == 3:
        guide_url = sys.argv[2]
    else:
        match = re.search(rb'url-tvg="([^",]+)', playlist.split(b"\n", 1)[0])
        if not match:
            sys.exit("The playlist names no guide; pass its URL as the second argument.")
        guide_url = match.group(1).decode()
    guide = fetch(guide_url)
    if guide[:2] == b"\x1f\x8b":
        guide = gzip.decompress(guide)
    OUT.mkdir(exist_ok=True)
    (OUT / "playlist.m3u").write_bytes(playlist)
    (OUT / "guide.xml").write_bytes(guide)
    print(f"{OUT}: playlist {len(playlist)} bytes, guide {len(guide)} bytes")


if __name__ == "__main__":
    main()
