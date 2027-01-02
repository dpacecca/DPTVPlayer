"""Recreate the running DPTV Web container from the newest dptv-player:latest, unless it is busy.

Only containers whose image is set to "dptv-player:latest" are touched, with the settings they
already have. Nothing happens when they are up to date. If a recording is running, or one starts
within BUSY_MINUTES, the container is left for the next run. If the new container does not stay up,
the old one is put back.

Run with --keep before building: it tags the images in use, so that a newer build does not remove
them while they are still needed for the update.

BUSY_CHECK=none skips the recording check, for containers that do not record.
"""
import http.client
import json
import os
import socket
import sys
import time
import urllib.parse

IMAGE = os.environ.get("IMAGE", "dptv-player:latest")
SOCKET = os.environ.get("DOCKER_SOCKET", "/var/run/docker.sock")
BUSY_CHECK = os.environ.get("BUSY_CHECK", "none")
BUSY_MINUTES = int(os.environ.get("BUSY_MINUTES", "10"))
SETTLE_SECONDS = int(os.environ.get("SETTLE_SECONDS", "20"))

# Runs inside the recorder: how many recordings are running or about to start.
BUSY_JS = """
const Database = require('better-sqlite3');
const db = new Database(process.env.DB_PATH || '/data/guide.db', { readonly: true });
const now = Date.now();
console.log(db.prepare(
  "SELECT COUNT(*) AS n FROM recordings WHERE status='recording' " +
  "OR (status='scheduled' AND rec_start <= ? AND rec_end > ?)"
).get(now + %d, now).n);
"""


class UnixConnection(http.client.HTTPConnection):
    def __init__(self):
        super().__init__("localhost", timeout=120)

    def connect(self):
        self.sock = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
        self.sock.settimeout(self.timeout)
        self.sock.connect(SOCKET)


def api(method, path, body=None, ok=(200, 201, 204, 304), raw=False):
    conn = UnixConnection()
    headers = {"Content-Type": "application/json"} if body is not None else {}
    conn.request(method, path, json.dumps(body) if body is not None else None, headers)
    resp = conn.getresponse()
    data = resp.read()
    conn.close()
    if resp.status not in ok:
        raise RuntimeError(f"{method} {path}: {resp.status} {data.decode(errors='replace')}")
    if raw:
        return data
    return json.loads(data) if data and data[:1] in (b"{", b"[") else None


def demux(data):
    """Docker's exec output: 8-byte frame headers (stream type, length) before each chunk."""
    out = {1: b"", 2: b""}
    while len(data) >= 8:
        size = int.from_bytes(data[4:8], "big")
        out[data[0]] = out.get(data[0], b"") + data[8:8 + size]
        data = data[8 + size:]
    return out[1].decode(), out[2].decode()


def busy(container):
    env = dict(e.split("=", 1) for e in container["Config"]["Env"] or [] if "=" in e)
    # As the app's own user, so SQLite never leaves root-owned files beside the database.
    user = f"{env.get('PUID', '99')}:{env.get('PGID', '100')}"
    exec_id = api("POST", f"/containers/{container['Id']}/exec", {
        "AttachStdout": True, "AttachStderr": True, "User": user, "WorkingDir": "/app",
        "Cmd": ["node", "-e", BUSY_JS % (BUSY_MINUTES * 60000)],
    })["Id"]
    stdout, stderr = demux(api("POST", f"/exec/{exec_id}/start", {"Detach": False, "Tty": False}, raw=True))
    if api("GET", f"/exec/{exec_id}/json")["ExitCode"] != 0:
        # Not knowing is not the same as idle.
        raise RuntimeError(f"could not check for recordings, leaving the container alone: {stderr.strip()}")
    return int(stdout.strip())


def create_body(container, old_image):
    """The container's own settings, without what it only inherited from its old image."""
    config = dict(container["Config"])
    base = old_image["Config"]
    config["Env"] = [e for e in config.get("Env") or [] if e not in (base.get("Env") or [])]
    for key in ("Cmd", "Entrypoint", "WorkingDir", "User", "Healthcheck", "StopSignal"):
        if config.get(key) == base.get(key):
            config.pop(key, None)
    labels = base.get("Labels") or {}
    config["Labels"] = {k: v for k, v in (config.get("Labels") or {}).items() if labels.get(k) != v}
    if container["Id"].startswith(config.get("Hostname") or "-"):
        config.pop("Hostname")  # Docker's default, the old container's ID
    config["Image"] = IMAGE

    host = dict(container["HostConfig"])
    mapped = {b.split(":")[1] for b in host.get("Binds") or []}
    mapped |= {m["Target"] for m in host.get("Mounts") or []}
    for mount in container.get("Mounts") or []:
        # An unmapped /data or /recordings lives in an anonymous volume: carry it over.
        if mount["Type"] == "volume" and mount["Destination"] not in mapped:
            host["Binds"] = (host.get("Binds") or []) + [f"{mount['Name']}:{mount['Destination']}"]

    endpoints = {}
    for name, net in (container["NetworkSettings"]["Networks"] or {}).items():
        aliases = [a for a in net.get("Aliases") or [] if not container["Id"].startswith(a)]
        endpoints[name] = {"IPAMConfig": net.get("IPAMConfig"), "Aliases": aliases or None}
    return {**config, "HostConfig": host, "NetworkingConfig": {"EndpointsConfig": endpoints}}


def redeploy(container, new_image_id):
    name = container["Name"].lstrip("/")
    running = container["State"]["Running"]
    if running and BUSY_CHECK != "none":
        count = busy(container)
        if count:
            print(f"{name}: {count} recording(s) running or about to start. Trying again later.")
            return
    try:
        old_image = api("GET", f"/images/{container['Image']}/json")
    except RuntimeError:
        print(f"{name}: its old image is gone, so all its current settings are kept as they are.")
        old_image = {"Config": {}}
    body = create_body(container, old_image)

    previous = f"{name}-previous"
    old_id = container["Id"]
    new_id = None
    if running:
        api("POST", f"/containers/{old_id}/stop?t=30")
    try:
        api("POST", f"/containers/{old_id}/rename?name={previous}")
        new_id = api("POST", "/containers/create?" + urllib.parse.urlencode({"name": name}), body)["Id"]
        if running:
            api("POST", f"/containers/{new_id}/start")
            time.sleep(SETTLE_SECONDS)
            state = api("GET", f"/containers/{new_id}/json")
            if not state["State"]["Running"] or state["State"]["Restarting"] or state["RestartCount"]:
                raise RuntimeError("the new container did not stay up")
    except Exception:
        print(f"{name}: update failed, putting the old container back.", file=sys.stderr)
        if new_id:
            api("DELETE", f"/containers/{new_id}?force=true")
        if api("GET", f"/containers/{old_id}/json")["Name"] != f"/{name}":
            api("POST", f"/containers/{old_id}/rename?name={name}")
        if running:
            api("POST", f"/containers/{old_id}/start")
        raise
    api("DELETE", f"/containers/{old_id}")
    print(f"{name}: now running {new_image_id[:19]}.")


def keep(containers):
    repo = IMAGE.rsplit(":", 1)[0]
    for container in containers:
        tag = "in-use-" + container["Name"].lstrip("/")
        try:
            api("POST", f"/images/{container['Image']}/tag?repo={repo}&tag={tag}")
        except RuntimeError as err:
            print(f"Could not keep the image of {container['Name'].lstrip('/')}: {err}")


def using_image():
    names = {IMAGE, IMAGE.removesuffix(":latest")}
    found = [c for c in api("GET", "/containers/json?all=true") if not c["Names"][0].endswith("-previous")]
    containers = [api("GET", f"/containers/{c['Id']}/json") for c in found]
    return [c for c in containers if c["Config"]["Image"] in names]


def main():
    containers = using_image()
    if "--keep" in sys.argv[1:]:
        keep(containers)
        return
    new_image_id = api("GET", f"/images/{IMAGE}/json")["Id"]
    if not containers:
        print(f"No container uses {IMAGE}. Set the container's Repository to it to get automatic updates.")
        return
    for container in containers:
        if container["Image"] == new_image_id:
            print(f"{container['Name'].lstrip('/')}: up to date.")
        else:
            redeploy(container, new_image_id)


if __name__ == "__main__":
    main()
