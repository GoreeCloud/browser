"""Interrupt a real writer on a disposable, set-up Proof emulator. No personal devices."""
import argparse
import http.server
import re
import threading
import time

import screens as ui


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--serial", required=True)
    ui.args = parser.parse_args()
    if not re.fullmatch(r"emulator-[0-9]+", ui.args.serial) or ui.shell("getprop ro.kernel.qemu").strip() != "1":
        raise RuntimeError("Emulator only")
    if f"tcp:{ui.PORT} tcp:{ui.PORT}" not in ui.adb("reverse", "--list"):
        raise RuntimeError("Use the screen suite's loopback reverse mapping")
    token = ui.MAP_NAME[6:16]
    if not re.fullmatch("[0-9a-f]{10}", token):
        raise RuntimeError("Invalid fixture")
    path = f"/{token}.bin"
    ui.ASK = ui.ASK.replace("/file.bin", path)
    requests = []

    class Site(ui.Site):
        def do_GET(self):
            if self.path == path:
                requests.append((self.headers.get("Range"), self.headers.get("If-Range")))
                self.path = "/file.bin"
            super().do_GET()

    def state():
        return next((d for d in ui.control("status")["downloads"] if d["name"] == ui.MAP_NAME), {})

    def row(pending):
        found = ui.shell(f"""content query --uri 'content://media/external/downloads?includePending=1' """
                         f"""--projection _id:is_pending --where "_data LIKE '%{token}%'" """).strip()
        one = re.fullmatch(rf"Row: 0 _id=([0-9]+), is_pending={int(pending)}", found)
        if not one:
            raise RuntimeError("Expected one matching MediaStore row with the requested pending state")
        return one[1]

    def require(ok, message):
        if not ok:
            raise RuntimeError(message)
        print("PASS", message, flush=True)

    with http.server.ThreadingHTTPServer(("127.0.0.1", ui.PORT), Site) as server:
        threading.Thread(target=server.serve_forever, daemon=True).start()
        ui.slow["wait"] = .8
        ui.restart()
        ui.control("open", url=ui.HOME + "/ask")
        require(ui.loaded("/ask"), "Fixture loaded")
        ui.tap("Get the map")
        require(ui.seen(f"Save {ui.MAP_NAME}?"), "Unique download prompt")
        ui.tap("Save", exact=True)
        require(ui.until(lambda: state().get("done", 0) > 0, 15), "Writer started")
        original = row(True)
        pid = ui.shell(f"pidof {ui.PACKAGE}").strip()
        sample = state()
        require(pid and sample["state"] == "Running" and 0 < sample["done"] < ui.SIZE, "Active at interruption")
        ui.shell(f"am force-stop {ui.PACKAGE}")
        require(not ui.shell(f"pidof {ui.PACKAGE}").strip(), "Proof stopped")
        prefix = ui.map_bytes(True)
        expected = (bytes(range(251)) * (ui.SIZE // 251 + 1))[:ui.SIZE]
        require(0 < len(prefix) < ui.SIZE and prefix == expected[:len(prefix)], f"Valid prefix of {len(prefix)} bytes")
        ui.restart()
        time.sleep(2)
        new_pid = ui.shell(f"pidof {ui.PACKAGE}").strip()
        require(new_pid and new_pid != pid and state().get("state") == "Stopped", "New process waits for Resume")
        require(row(True) == original and ui.map_bytes(True) == prefix, "Same pending file and bytes")
        ui.tap("Menu", exact=True)
        ui.reach("Downloads")
        ui.tap("Downloads")
        require(ui.seen(ui.MAP_NAME) and requests == [(None, None)], "No automatic retry")
        ui.slow["wait"] = .015
        ui.tap("Resume", exact=True)
        require(ui.until(lambda: state().get("state") == "Done", 40), "Manual retry finished")
        require(requests == [(None, None)] * 2, "No speculative range")
        require(row(False) == original, "Published original row without a duplicate")
        require(ui.map_bytes(False) == expected, "All final bytes match")
        server.shutdown()


if __name__ == "__main__":
    main()
