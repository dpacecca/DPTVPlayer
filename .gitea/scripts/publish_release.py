"""Create (or update) the release for $RELEASE_TAG in Gitea and in the public GitHub releases repo.

Usage: publish_release.py APK NOTES_FILE
Running it again for the same tag replaces the notes and the APK.
"""
import json
import os
import sys
import urllib.error
import urllib.parse
import urllib.request

GITHUB_RELEASES_REPO = "dpacecca/DPTVPlayer-releases"


def call(method, url, token, data=None, content_type="application/json"):
    headers = {"Authorization": f"token {token}", "Accept": "application/json", "User-Agent": "dptv-ci"}
    if data is not None:
        headers["Content-Type"] = content_type
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    with urllib.request.urlopen(req, timeout=600) as resp:
        body = resp.read()
    return json.loads(body) if body else None


def upsert_release(repo_url, token, tag, notes, target=None):
    payload = {"tag_name": tag, "name": f"DPTVPlayer {tag}", "body": notes}
    try:
        existing = call("GET", f"{repo_url}/releases/tags/{tag}", token)
    except urllib.error.HTTPError as err:
        if err.code != 404:
            raise
        if target:
            payload["target_commitish"] = target
        return call("POST", f"{repo_url}/releases", token, json.dumps(payload).encode())
    return call("PATCH", f"{repo_url}/releases/{existing['id']}", token, json.dumps(payload).encode())


def publish_gitea(apk, name, notes, tag):
    repo = f"{os.environ['GITEA_API'].rstrip('/')}/repos/{os.environ['GITEA_REPO']}"
    token = os.environ["GITEA_TOKEN_VALUE"]
    release = upsert_release(repo, token, tag, notes, os.environ.get("GITHUB_SHA"))
    assets = f"{repo}/releases/{release['id']}/assets"
    for asset in call("GET", assets, token):
        if asset["name"] == name:
            call("DELETE", f"{assets}/{asset['id']}", token)
    boundary = "dptv-apk-boundary"
    body = (
        f"--{boundary}\r\nContent-Disposition: form-data; name=\"attachment\"; filename=\"{name}\"\r\n"
        "Content-Type: application/vnd.android.package-archive\r\n\r\n"
    ).encode() + apk + f"\r\n--{boundary}--\r\n".encode()
    query = urllib.parse.urlencode({"name": name})
    call("POST", f"{assets}?{query}", token, body, f"multipart/form-data; boundary={boundary}")


def publish_github(apk, name, notes, tag):
    repo = f"https://api.github.com/repos/{GITHUB_RELEASES_REPO}"
    token = os.environ["RELEASES_REPO_TOKEN"]
    # No target: the tag is created on that repository's default branch.
    release = upsert_release(repo, token, tag, notes)
    for asset in release.get("assets", []):
        if asset["name"] == name:
            call("DELETE", f"{repo}/releases/assets/{asset['id']}", token)
    query = urllib.parse.urlencode({"name": name})
    upload = release["upload_url"].split("{")[0]
    call("POST", f"{upload}?{query}", token, apk, "application/vnd.android.package-archive")


def main():
    apk_path, notes_path = sys.argv[1:3]
    tag = os.environ["RELEASE_TAG"]
    if not os.environ.get("RELEASES_REPO_TOKEN"):
        sys.exit("RELEASES_REPO_TOKEN is not set: the in-app updater would not see this release.")
    with open(apk_path, "rb") as fh:
        apk = fh.read()
    with open(notes_path, encoding="utf-8") as fh:
        notes = fh.read()
    name = os.path.basename(apk_path)
    publish_gitea(apk, name, notes, tag)
    print(f"Gitea release {tag} published.")
    publish_github(apk, name, notes, tag)
    print(f"GitHub release {tag} published in {GITHUB_RELEASES_REPO}.")


if __name__ == "__main__":
    main()
