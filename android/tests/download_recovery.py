"""Stop Proof beside publication, inside a range write, and after its partial file changed.

Disposable, set-up Proof emulators only. Synthetic data on the screen suite's loopback mapping.
"""
import argparse
import http.server
import re
import threading
import time
import uuid

import screens as ui

ASK = ui.ASK
EXPECTED = (bytes(range(251)) * (ui.SIZE // 251 + 1))[:ui.SIZE]
results = []


def require(ok, message):
    if not ok:
        raise RuntimeError(message)
    results.append(message)
    print("PASS", message, flush=True)


class Fixture:
    """One download with a name and address of its own, so no run can pass on an older file."""
    path = ""
    requests = []

    def __init__(self, name, wait):
        self.token = uuid.uuid4().hex[:10]
        ui.MAP_NAME = f"Cedar {self.token}.bin"
        Fixture.path = f"/{self.token}.bin"
        Fixture.requests = []
        ui.ASK = ASK.replace("/file.bin", Fixture.path)
        ui.slow["wait"] = wait
        print(f"-- {name}", flush=True)

    def start(self, hold=None, private=False):
        ui.restart()
        if hold:
            ui.control("holdPublication", side=hold)
        ui.control("open", url=ui.HOME + "/ask", private=private)
        if not ui.loaded("/ask"):
            raise RuntimeError("Fixture did not load")
        ui.tap("Get the map")
        if not ui.seen(f"Save {ui.MAP_NAME}?"):
            raise RuntimeError("No download prompt")
        ui.tap("Save", exact=True)

    def state(self):
        return next((d for d in ui.control("status")["downloads"] if d["name"] == ui.MAP_NAME), {})

    def rows(self):
        found = ui.shell("content query --uri 'content://media/external/downloads?includePending=1' "
                         f"""--projection _id:is_pending --where "_data LIKE '%{self.token}%'" """)
        return [(int(i), p == "1") for i, p in re.findall(r"_id=([0-9]+), is_pending=([01])", found)]

    def stop(self):
        pid = ui.shell(f"pidof {ui.PACKAGE}").strip()
        ui.shell(f"am force-stop {ui.PACKAGE}")
        require(pid and not ui.shell(f"pidof {ui.PACKAGE}").strip(), "The process stopped")

    def downloads(self):
        ui.tap("Menu", exact=True)
        ui.reach("Downloads")
        ui.tap("Downloads")
        if not ui.seen(ui.MAP_NAME):
            raise RuntimeError("The download is not on the list")

    def press(self, label):
        """Older downloads can offer the same button, so take the one beside this file's name."""
        def beside():
            nodes = list(ui.screen().all())
            middle = lambda n: (n.box[1] + n.box[3]) / 2
            name = next((n for n in nodes if ui.MAP_NAME in (n.text, n.name)), None)
            buttons = [n for n in nodes if label in (n.text, n.name)]
            best = min(buttons, key=lambda n: abs(middle(n) - middle(name)), default=None) if name else None
            return best if best and abs(middle(best) - middle(name)) < 100 else None
        button = ui.until(beside, 12)
        if not button:
            raise RuntimeError(f"No {label} beside {ui.MAP_NAME}")
        ui.shell(f"input tap {(button.box[0] + button.box[2]) // 2} {(button.box[1] + button.box[3]) // 2}")
        time.sleep(.9)

    def finishes(self, row, seconds=40):
        require(ui.until(lambda: self.state().get("state") == "Done", seconds), "The download is done")
        require(self.state()["done"] == ui.SIZE, "The list shows the whole size")
        require(self.rows() == [(row, False)], "One published file, in the expected row")
        require(ui.map_bytes(False) == EXPECTED, "All final bytes match")


def publication(side):
    """Every byte is stored. Browser ends just before or just after Android publishes the file."""
    f = Fixture(f"Stopped {side} publication", .005)
    f.start(hold=side)
    require(ui.until(lambda: ui.control("status")["publicationHeld"] == side, 90), f"Held {side} publication")
    rows = f.rows()
    require(len(rows) == 1 and rows[0][1] == (side == "before"), f"The file is {'pending' if side == 'before' else 'published'}")
    require(ui.map_bytes(side == "before") == EXPECTED, "Every byte is stored already")
    f.stop()
    ui.restart()
    f.finishes(rows[0][0], 12)
    require(f.requests == [(None, None)], "Nothing was requested again")


def damaged():
    """The record says complete, but the stored file is not. It must never be published."""
    f = Fixture("Shortened after the record was saved", .005)
    f.start(hold="before")
    require(ui.until(lambda: ui.control("status")["publicationHeld"] == "before", 90), "Held before publication")
    row = f.rows()[0][0]
    f.stop()
    ui.shell(f"truncate -s 1000000 '{ui.map_path(True)}'")
    require(len(ui.map_bytes(True)) == 1_000_000, "The pending file was shortened")
    ui.restart()
    time.sleep(3)
    require(f.state().get("state") == "Stopped" and f.state()["done"] == 0, "It waits for Resume and claims nothing")
    require(f.rows() == [(row, True)] and f.requests == [(None, None)], "Not published and not requested again")
    f.downloads()
    f.press("Resume")
    f.finishes(row)
    require(f.requests == [(None, None)] * 2, "Resume requested the whole file")


def pause(f):
    if not ui.until(lambda: f.state().get("done", 0) > 0, 20):
        raise RuntimeError("The writer did not start")
    f.press("Pause")
    time.sleep(2)
    settled = f.state()
    require(settled["state"] == "Paused" and 0 < settled["done"] < ui.SIZE and ui.map_bytes(True) == EXPECTED[:settled["done"]],
            f"Paused with {settled['done']} matching bytes")
    return settled["done"]


def ranged():
    """A range write is interrupted. The next process may not trust the offset it began with."""
    f = Fixture("Stopped inside a resumed range", .8)
    f.start()
    offset = pause(f)
    row = f.rows()[0][0]
    f.press("Resume")
    require(ui.until(lambda: f.state().get("done", 0) > offset, 20) and f.state()["state"] == "Running", "The range is being written")
    require(f.requests == [(None, None), (f"bytes={offset}-", '"one"')], "It asked for exactly the missing range")
    f.stop()
    prefix = ui.map_bytes(True)
    require(offset < len(prefix) < ui.SIZE and prefix == EXPECTED[:len(prefix)], f"Interrupted with {len(prefix)} matching bytes")
    ui.restart()
    time.sleep(2)
    require(f.state().get("state") == "Stopped" and f.state()["done"] == 0 and len(f.requests) == 2, "It waits for Resume without an offset")
    require(f.rows() == [(row, True)] and ui.map_bytes(True) == prefix, "The same pending file is untouched")
    ui.slow["wait"] = .01
    f.downloads()
    f.press("Resume")
    f.finishes(row)
    require(f.requests[2:] == [(None, None)], "The whole file was requested once")


def changed():
    """A paused file is a different size than its record. One Resume finds out, the next starts over."""
    f = Fixture("Changed while paused", .8)
    f.start()
    offset = pause(f)
    row = f.rows()[0][0]
    ui.shell(f"truncate -s {offset - 1000} '{ui.map_path(True)}'")
    require(len(ui.map_bytes(True)) == offset - 1000, "The paused file was shortened")
    ui.slow["wait"] = .01
    f.press("Resume")
    require(ui.until(lambda: f.state().get("state") == "Stopped" and f.state()["done"] == 0, 20), "The range was refused and the offset dropped")
    require(len(ui.map_bytes(True)) == offset - 1000, "Nothing was appended")
    f.press("Resume")
    f.finishes(row)
    require(f.requests[-1] == (None, None) and len(f.requests) == 3, "The second Resume requested the whole file")


def gone():
    """Android removes pending files that wait too long. Resume must be able to start again."""
    f = Fixture("Removed while paused", .8)
    f.start()
    pause(f)
    row = f.rows()[0][0]
    path = ui.map_path(True)
    said = ui.shell(f"su 2000 content delete --uri 'content://media/external/downloads/{row}?includePending=1' 2>&1").strip()  # Android 16 knows no app for root.
    if f.rows():
        print("INFO content delete left the row.", said[:300], flush=True)
        ui.shell(f"rm '{path}'")  # Through shared storage, which takes the row along.
    require(f.rows() == [], "The pending file is gone")
    ui.slow["wait"] = .01
    f.press("Resume")
    require(ui.until(lambda: f.state().get("state") == "Stopped" and f.state()["done"] == 0, 20), "The offset was dropped with the file")
    f.press("Resume")
    require(ui.until(lambda: len(f.rows()) == 1, 20), "The next Resume made one new file")
    f.finishes(f.rows()[0][0])
    require(f.requests[-1] == (None, None), "It requested the whole file")


def missing():
    """The row is there, but its file is not. A record in either form must not block Resume."""
    f = Fixture("File missing behind its row", .005)
    f.start(hold="before")
    require(ui.until(lambda: ui.control("status")["publicationHeld"] == "before", 90), "Held before publication")
    row = f.rows()[0][0]
    f.stop()
    # Below the shared storage layer, because deleting through it also removes the row.
    ui.shell(f"""su 0 sh -c 'rm "{ui.map_path(True).replace("/sdcard", "/data/media/0")}"'""")
    left = ui.shell(f"""su 0 sh -c 'ls /data/media/0/Download/ | grep -c {f.token}'""").strip()
    require(left == "0" and f.rows() == [(row, True)], "Only the row is left")
    ui.restart()
    time.sleep(3)
    require(f.state().get("state") == "Stopped" and f.state()["done"] == 0 and f.rows() == [(row, True)], "Not published, and it claims nothing")
    f.downloads()
    f.press("Resume")
    f.finishes(row)
    require(f.requests == [(None, None)] * 2, "Resume requested the whole file")


def private():
    """A private download leaves nothing behind after a sudden stop. A paused ordinary one and another app's file stay."""
    kept = Fixture("An ordinary download to keep", .8)
    kept.start()
    offset = pause(kept)
    row, name = kept.rows()[0][0], ui.MAP_NAME
    other = f"Other {uuid.uuid4().hex[:10]}.bin"
    ui.shell(f"content insert --uri content://media/external/downloads --bind _display_name:s:'{other}' --bind is_pending:i:1")
    others = lambda: ui.shell("content query --uri 'content://media/external/downloads?includePending=1' "
                              f"""--projection _id:is_pending --where "_display_name='{other}'" """).count("is_pending=1")
    require(others() == 1, "Another app has an unfinished file too")
    f = Fixture("Private and stopped", .8)
    f.start(private=True)
    require(ui.until(lambda: f.state().get("done", 0) > 0, 20), "The private download is being written")
    require(f.rows() and f.rows()[0][1], "Its unfinished file is there")
    f.stop()
    require(len(f.rows()) == 1, "The stop leaves it behind")
    ui.restart()
    cleared = ui.until(lambda: f.rows() == [], 20)
    if not cleared:
        print("INFO", ui.shell("logcat -d -s Browser:I").splitlines()[-8:], flush=True)
        print("INFO", ui.shell("content query --uri 'content://media/external/downloads?includePending=1' "
                               "--projection _id:is_pending:owner_package_name:date_added:is_trashed:volume_name "
                               f"""--where "_data LIKE '%{f.token}%'" """).strip(), ui.shell("date +%s").strip(), flush=True)
    require(cleared, "The next start removes it")
    require(not f.state(), "The list does not know it")
    ui.MAP_NAME = name
    require(kept.rows() == [(row, True)] and ui.map_bytes(True) == EXPECTED[:offset] and kept.state()["done"] == offset, "The ordinary download is untouched")
    require(others() == 1, "So is the other app's file")
    ui.shell(f"""content delete --uri 'content://media/external/downloads?includePending=1' --where "_display_name='{other}'" """)
    require(others() == 0, "The other app's file is cleared away")


CASES = {"after": lambda: publication("after"), "before": lambda: publication("before"), "damaged": damaged,
         "ranged": ranged, "changed": changed, "gone": gone, "missing": missing, "private": private}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--serial", required=True)
    parser.add_argument("--only", default=",".join(CASES))
    ui.args = parser.parse_args()
    if not re.fullmatch(r"emulator-[0-9]+", ui.args.serial) or ui.shell("getprop ro.kernel.qemu").strip() != "1":
        raise RuntimeError("Emulator only")
    if f"tcp:{ui.PORT} tcp:{ui.PORT}" not in ui.adb("reverse", "--list"):
        raise RuntimeError("Use the screen suite's loopback reverse mapping")

    class Site(ui.Site):
        def do_GET(self):
            if self.path == Fixture.path:
                Fixture.requests.append((self.headers.get("Range"), self.headers.get("If-Range")))
                self.path = "/file.bin"
            super().do_GET()

    failed = []
    with http.server.ThreadingHTTPServer(("127.0.0.1", ui.PORT), Site) as server:
        threading.Thread(target=server.serve_forever, daemon=True).start()
        for name in ui.args.only.split(","):
            try:
                CASES[name]()
            except Exception as error:
                failed.append(name)
                download = next((d for d in ui.control("status")["downloads"] if d["name"] == ui.MAP_NAME), {})
                print(f"FAIL {name}: {error!r} {download} {Fixture.requests}", flush=True)
        server.shutdown()
    print(f"{len(results)} checks passed. Failed cases: {', '.join(failed) or 'none'}")
    raise SystemExit(bool(failed))


if __name__ == "__main__":
    main()
